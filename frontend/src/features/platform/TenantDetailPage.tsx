import {
  CheckCircleTwoTone,
  CloseCircleTwoTone,
  EditOutlined,
  PlayCircleOutlined,
  StopOutlined,
} from '@ant-design/icons';
import {
  Button,
  Card,
  Col,
  Descriptions,
  Divider,
  Flex,
  Row,
  Skeleton,
  Space,
  Statistic,
  Tag,
  Timeline,
  Typography,
} from 'antd';
import { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useAuth } from '@/shared/auth/useAuth';
import {
  formatDate,
  formatDateTime,
  formatLimit,
  formatMoney,
  humanize,
  moduleLabel,
} from '@/shared/ui/format';
import { PageHeader } from '@/shared/ui/PageHeader';
import { EmptyState, ErrorState } from '@/shared/ui/states';
import { StatusBadge } from '@/shared/ui/StatusBadge';
import { PERMS, platformApi, type TenantStatus } from './api';
import { ResendInvitationButton } from './ResendInvitationButton';
import { EditTenantDialog, StatusChangeDialog } from './TenantActions';

type OpenDialog = 'edit' | 'suspend' | 'reactivate' | null;

const SUSPENDABLE = new Set<TenantStatus>(['TRIAL', 'ACTIVE', 'GRACE', 'READ_ONLY']);
const TIMELINE_COLOR: Partial<Record<TenantStatus, string>> = {
  ACTIVE: 'green',
  TRIAL: 'blue',
  SUSPENDED: 'red',
  GRACE: 'orange',
  READ_ONLY: 'orange',
  CLOSED: 'gray',
};

function Allowed({ ok, yes, no }: { ok: boolean; yes: string; no: string }) {
  return (
    <Space size={6}>
      {ok ? (
        <CheckCircleTwoTone twoToneColor="#16a34a" />
      ) : (
        <CloseCircleTwoTone twoToneColor="#dc2626" />
      )}
      {ok ? yes : no}
    </Space>
  );
}

export function TenantDetailPage() {
  const { id = '' } = useParams();
  const { hasPermission } = useAuth();
  const [dialog, setDialog] = useState<OpenDialog>(null);
  const [revision, setRevision] = useState(0);

  // Detail, entitlements and history load in parallel; each part shows its own state.
  const tenant = useApiQuery(`tenant:${id}:${revision}`, (s) => platformApi.getTenant(id, s));
  const entitlements = useApiQuery(`ent:${id}:${revision}`, (s) => platformApi.entitlements(id, s));
  const history = useApiQuery(`hist:${id}:${revision}`, (s) => platformApi.statusHistory(id, s));

  const afterChange = () => {
    setDialog(null);
    setRevision((r) => r + 1);
  };
  const closeDialog = () => {
    if (dialog === 'edit') tenant.reload(); // after a 409 newer data exists
    setDialog(null);
  };

  const t = tenant.data;
  const crumbs = [
    { label: 'Platform' },
    { label: 'Tenants', to: '/platform/tenants' },
    { label: t?.name ?? 'Tenant' },
  ];

  if (tenant.error && !t) {
    return (
      <>
        <PageHeader title="Tenant" breadcrumb={crumbs} />
        <Card>
          <ErrorState error={tenant.error} onRetry={tenant.reload} />
        </Card>
      </>
    );
  }
  if (!t) {
    return (
      <>
        <PageHeader title={<Skeleton.Input active size="small" />} breadcrumb={crumbs} />
        <Card>
          <Skeleton active paragraph={{ rows: 6 }} />
        </Card>
      </>
    );
  }

  const canUpdate = hasPermission(PERMS.tenantUpdate) && t.status !== 'CLOSED';
  const canSuspend = hasPermission(PERMS.tenantSuspend);
  const ent = entitlements.data;

  return (
    <>
      <PageHeader
        title={t.name}
        tags={<StatusBadge status={t.status} />}
        subtitle={
          <Space size={8} separator={<Divider orientation="vertical" />} wrap>
            <Typography.Text code copyable>
              {t.code}
            </Typography.Text>
            <span>Registered {formatDate(t.createdAt)}</span>
            <span>{t.country}</span>
          </Space>
        }
        breadcrumb={crumbs}
        extra={
          <>
            {canUpdate && (
              <Button icon={<EditOutlined />} onClick={() => setDialog('edit')}>
                Edit details
              </Button>
            )}
            {canSuspend && SUSPENDABLE.has(t.status) && (
              <Button danger icon={<StopOutlined />} onClick={() => setDialog('suspend')}>
                Suspend
              </Button>
            )}
            {canSuspend && t.status === 'SUSPENDED' && (
              <Button
                type="primary"
                icon={<PlayCircleOutlined />}
                onClick={() => setDialog('reactivate')}
              >
                Reactivate
              </Button>
            )}
          </>
        }
      />

      <Row gutter={[16, 16]}>
        <Col xs={24} xl={14}>
          <Space orientation="vertical" size={16} style={{ width: '100%' }}>
            <Card title="Organisation">
              <Descriptions
                column={{ xs: 1, sm: 2 }}
                size="small"
                items={[
                  { key: 'legal', label: 'Legal name', children: t.legalName ?? '—' },
                  { key: 'country', label: 'Country', children: t.country },
                  { key: 'region', label: 'Data region', children: t.region },
                  { key: 'domain', label: 'Company domain', children: t.companyDomain ?? '—' },
                  { key: 'source', label: 'Signed up via', children: humanize(t.signupSource) },
                  { key: 'created', label: 'Registered', children: formatDateTime(t.createdAt) },
                ]}
              />
              <Divider style={{ margin: '16px 0' }} />
              <Flex justify="space-between" align="center" gap={12} wrap>
                <div>
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    Primary administrator
                  </Typography.Text>
                  <div>
                    <Typography.Text strong>{t.primaryAdmin.name}</Typography.Text>
                  </div>
                  <Typography.Text type="secondary">{t.primaryAdmin.email}</Typography.Text>
                </div>
                {canUpdate && (
                  <ResendInvitationButton email={t.primaryAdmin.email} name={t.primaryAdmin.name} />
                )}
              </Flex>
            </Card>

            <Card title="Subscription">
              {t.subscription ? (
                <Descriptions
                  column={{ xs: 1, sm: 2 }}
                  size="small"
                  items={[
                    {
                      key: 'plan',
                      label: 'Plan',
                      children: (
                        <Space size={6}>
                          <Typography.Text strong>{t.subscription.planCode}</Typography.Text>
                          <Tag>v{t.subscription.planVersion}</Tag>
                        </Space>
                      ),
                    },
                    {
                      key: 'status',
                      label: 'Status',
                      children: <StatusBadge status={t.subscription.status} />,
                    },
                    {
                      key: 'period',
                      label: 'Current period',
                      children: `${formatDate(t.subscription.periodStart)} – ${formatDate(t.subscription.periodEnd)}`,
                    },
                    { key: 'price', label: 'Price', children: formatMoney(t.subscription.price) },
                  ]}
                />
              ) : (
                <EmptyState title="No current subscription." />
              )}
            </Card>
          </Space>
        </Col>

        <Col xs={24} xl={10}>
          <Space orientation="vertical" size={16} style={{ width: '100%' }}>
            <Card title="What they can use now">
              {entitlements.isLoading && <Skeleton active paragraph={{ rows: 3 }} />}
              {entitlements.error && (
                <ErrorState error={entitlements.error} onRetry={entitlements.reload} compact />
              )}
              {ent && (
                <>
                  <Flex gap={24} wrap style={{ marginBottom: 16 }}>
                    <Allowed ok={ent.loginAllowed} yes="Sign-in allowed" no="Sign-in blocked" />
                    <Allowed ok={ent.writesAllowed} yes="Changes allowed" no="Read-only" />
                  </Flex>
                  <Row gutter={16}>
                    <Col span={8}>
                      <Statistic title="Employees" value={formatLimit(ent.limits?.maxEmployees)} />
                    </Col>
                    <Col span={8}>
                      <Statistic title="Users" value={formatLimit(ent.limits?.maxUsers)} />
                    </Col>
                    <Col span={8}>
                      <Statistic
                        title="Storage"
                        value={formatLimit(ent.limits?.maxStorageGb, ' GB')}
                      />
                    </Col>
                  </Row>
                  <Divider titlePlacement="start" style={{ margin: '16px 0 12px' }}>
                    Modules ({ent.modules.length})
                  </Divider>
                  <Flex gap={6} wrap>
                    {[...ent.modules].sort().map((m) => (
                      <Tag key={m} color="blue" style={{ marginInlineEnd: 0 }}>
                        {moduleLabel(m)}
                      </Tag>
                    ))}
                  </Flex>
                </>
              )}
            </Card>

            <Card title="Status history">
              {history.isLoading && <Skeleton active paragraph={{ rows: 3 }} />}
              {history.error && (
                <ErrorState error={history.error} onRetry={history.reload} compact />
              )}
              {history.data?.length === 0 && <EmptyState title="No status changes yet." />}
              {history.data && history.data.length > 0 && (
                <Timeline
                  items={history.data.map((h) => ({
                    key: `${h.changedAt}-${h.toStatus}`,
                    color: TIMELINE_COLOR[h.toStatus] ?? 'gray',
                    title: (
                      <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                        {formatDateTime(h.changedAt)}
                      </Typography.Text>
                    ),
                    content: (
                      <>
                        <Space size={6} wrap>
                          {h.fromStatus && (
                            <>
                              <StatusBadge status={h.fromStatus} />
                              <span aria-label="to">→</span>
                            </>
                          )}
                          <StatusBadge status={h.toStatus} />
                        </Space>
                        <div style={{ marginTop: 4 }}>{h.reason}</div>
                      </>
                    ),
                  }))}
                />
              )}
            </Card>
          </Space>
        </Col>
      </Row>

      {dialog === 'edit' && (
        <EditTenantDialog tenant={t} onDone={afterChange} onClose={closeDialog} />
      )}
      {(dialog === 'suspend' || dialog === 'reactivate') && (
        <StatusChangeDialog tenant={t} action={dialog} onDone={afterChange} onClose={closeDialog} />
      )}
    </>
  );
}
