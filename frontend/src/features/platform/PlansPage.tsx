import { CloudUploadOutlined } from '@ant-design/icons';
import {
  Button,
  Card,
  Col,
  Collapse,
  Descriptions,
  Flex,
  Popconfirm,
  Row,
  Skeleton,
  Space,
  Switch,
  Tag,
  Typography,
} from 'antd';
import { useState } from 'react';
import { ApiError } from '@/shared/api/client';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useAuth } from '@/shared/auth/useAuth';
import { formatLimit, formatMoney, moduleLabel } from '@/shared/ui/format';
import { PageHeader } from '@/shared/ui/PageHeader';
import { EmptyState, ErrorState } from '@/shared/ui/states';
import { StatusBadge } from '@/shared/ui/StatusBadge';
import { useToast } from '@/shared/ui/toast';
import { byTier, PERMS, platformApi, type Plan } from './api';

function PlanCard({
  plan,
  canPublish,
  publishing,
  onPublish,
}: {
  plan: Plan;
  canPublish: boolean;
  publishing: boolean;
  onPublish: (p: Plan) => void;
}) {
  const per = plan.pricingModel === 'PER_EMPLOYEE' ? 'per employee' : 'flat';
  return (
    <Card
      role="article"
      aria-labelledby={`plan-${plan.id}`}
      style={{ height: '100%', opacity: plan.status === 'RETIRED' ? 0.7 : 1 }}
      styles={{ body: { display: 'flex', flexDirection: 'column', gap: 12, height: '100%' } }}
    >
      <Flex justify="space-between" align="flex-start" gap={8}>
        <div>
          <Typography.Title level={4} id={`plan-${plan.id}`} style={{ margin: 0 }}>
            {plan.name}{' '}
            <Typography.Text type="secondary" style={{ fontSize: 13, fontWeight: 400 }}>
              v{plan.version}
            </Typography.Text>
          </Typography.Title>
          <Typography.Text code>{plan.code}</Typography.Text>
        </div>
        <StatusBadge status={plan.status} />
      </Flex>

      <div>
        <Typography.Text style={{ fontSize: 26, fontWeight: 700 }} className="tabular">
          {formatMoney(plan.price)}
        </Typography.Text>
        <Typography.Text type="secondary" style={{ display: 'block' }}>
          {per} / {plan.billingPeriod === 'ANNUAL' ? 'year' : 'month'}
        </Typography.Text>
      </div>
      {plan.description && (
        <Typography.Paragraph type="secondary" style={{ margin: 0 }}>
          {plan.description}
        </Typography.Paragraph>
      )}

      <Descriptions
        column={1}
        size="small"
        items={[
          {
            key: 'trial',
            label: 'Trial',
            children: plan.trialDays ? `${plan.trialDays} days` : 'None',
          },
          { key: 'emp', label: 'Employees', children: formatLimit(plan.limits.maxEmployees) },
          { key: 'users', label: 'Users', children: formatLimit(plan.limits.maxUsers) },
          {
            key: 'storage',
            label: 'Storage',
            children: formatLimit(plan.limits.maxStorageGb, ' GB'),
          },
        ]}
      />

      <Collapse
        size="small"
        ghost
        items={[
          {
            key: 'modules',
            label: `${plan.entitledModules.length} modules (${plan.modules.length} chosen, the rest included)`,
            children: (
              <Flex gap={6} wrap>
                {[...plan.entitledModules].sort().map((m) => (
                  <Tag
                    key={m}
                    color={plan.modules.includes(m) ? 'blue' : undefined}
                    style={{ marginInlineEnd: 0 }}
                  >
                    {moduleLabel(m)}
                  </Tag>
                ))}
              </Flex>
            ),
          },
        ]}
      />

      {plan.status === 'DRAFT' && canPublish && (
        <Popconfirm
          title={`Publish ${plan.name} v${plan.version}?`}
          description="It becomes sellable; the previous published version is retired."
          okText="Publish"
          onConfirm={() => onPublish(plan)}
        >
          <Button
            type="primary"
            icon={<CloudUploadOutlined />}
            loading={publishing}
            style={{ marginTop: 'auto' }}
          >
            Publish
          </Button>
        </Popconfirm>
      )}
    </Card>
  );
}

/** Sellable plans with their limits and modules (read-only here; plan editing comes later). */
export function PlansPage() {
  const { hasPermission } = useAuth();
  const toast = useToast();
  const plans = useApiQuery('plans', (signal) => platformApi.listPlans(signal));
  const [publishing, setPublishing] = useState<string | null>(null);
  const [showRetired, setShowRetired] = useState(false);

  const publish = async (plan: Plan) => {
    if (publishing) return;
    setPublishing(plan.id);
    try {
      await platformApi.publishPlan(plan.id);
      toast.success(`${plan.name} v${plan.version} is published.`);
      plans.reload();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not publish the plan.');
    } finally {
      setPublishing(null);
    }
  };

  const visible = (plans.data?.filter((p) => showRetired || p.status !== 'RETIRED') ?? []).sort(
    byTier,
  );
  const retiredCount = plans.data?.filter((p) => p.status === 'RETIRED').length ?? 0;

  return (
    <>
      <PageHeader
        title="Plans"
        subtitle="What each plan costs, its limits and the modules it includes."
        breadcrumb={[{ label: 'Platform' }, { label: 'Plans' }]}
        extra={
          retiredCount > 0 && (
            <Space>
              <Switch
                checked={showRetired}
                onChange={setShowRetired}
                aria-label={`Show retired versions (${retiredCount})`}
              />
              <Typography.Text>Show retired versions ({retiredCount})</Typography.Text>
            </Space>
          )
        }
      />

      {plans.isLoading && (
        <Row gutter={[16, 16]}>
          {[0, 1, 2, 3].map((i) => (
            <Col key={i} xs={24} md={12} xl={6}>
              <Card>
                <Skeleton active paragraph={{ rows: 6 }} />
              </Card>
            </Col>
          ))}
        </Row>
      )}
      {plans.error && (
        <Card>
          <ErrorState error={plans.error} onRetry={plans.reload} />
        </Card>
      )}
      {plans.data && visible.length === 0 && (
        <Card>
          <EmptyState title="No plans yet." />
        </Card>
      )}

      <Row gutter={[16, 16]}>
        {visible.map((p) => (
          <Col key={p.id} xs={24} md={12} xl={6}>
            <PlanCard
              plan={p}
              canPublish={hasPermission(PERMS.planConfigure)}
              publishing={publishing === p.id}
              onPublish={(plan) => void publish(plan)}
            />
          </Col>
        ))}
      </Row>
    </>
  );
}
