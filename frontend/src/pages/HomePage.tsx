import {
  ApartmentOutlined,
  ArrowRightOutlined,
  CheckCircleOutlined,
  ClockCircleOutlined,
  ProfileOutlined,
  StopOutlined,
} from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Row,
  Space,
  Statistic,
  Tag,
  Typography,
} from 'antd';
import type { ReactNode } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { platformApi, type TenantStatus } from '@/features/platform/api';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useAuth } from '@/shared/auth/useAuth';
import { humanize } from '@/shared/ui/format';
import { PageHeader } from '@/shared/ui/PageHeader';

/** Total from a one-row page: the server counts, the browser never loads the list. */
function useTenantCount(status?: TenantStatus, enabled = true) {
  return useApiQuery(enabled ? `count:${status ?? 'all'}` : null, (signal) =>
    platformApi.listTenants(
      { page: 0, size: 1, status, sort: 'createdAt', direction: 'desc' },
      signal,
    ),
  );
}

function StatCard({
  title,
  query,
  icon,
  color,
  onOpen,
}: {
  title: string;
  query: ReturnType<typeof useTenantCount>;
  icon: ReactNode;
  color: string;
  onOpen: () => void;
}) {
  return (
    <Card hoverable onClick={onOpen} styles={{ body: { padding: 20 } }}>
      <Statistic
        title={title}
        value={query.error ? '—' : (query.meta?.totalElements ?? 0)}
        loading={query.isLoading}
        prefix={<span style={{ color, marginInlineEnd: 4 }}>{icon}</span>}
      />
    </Card>
  );
}

function PlatformOverview() {
  const navigate = useNavigate();
  const all = useTenantCount();
  const active = useTenantCount('ACTIVE');
  const trial = useTenantCount('TRIAL');
  const suspended = useTenantCount('SUSPENDED');
  const open = (status?: TenantStatus) =>
    navigate(status ? `/platform/tenants?status=${status}` : '/platform/tenants');

  return (
    <>
      <Row gutter={[16, 16]}>
        <Col xs={24} sm={12} xl={6}>
          <StatCard
            title="All tenants"
            query={all}
            icon={<ApartmentOutlined />}
            color="#2f5bd3"
            onOpen={() => open()}
          />
        </Col>
        <Col xs={24} sm={12} xl={6}>
          <StatCard
            title="Active"
            query={active}
            icon={<CheckCircleOutlined />}
            color="#16a34a"
            onOpen={() => open('ACTIVE')}
          />
        </Col>
        <Col xs={24} sm={12} xl={6}>
          <StatCard
            title="In trial"
            query={trial}
            icon={<ClockCircleOutlined />}
            color="#0ea5e9"
            onOpen={() => open('TRIAL')}
          />
        </Col>
        <Col xs={24} sm={12} xl={6}>
          <StatCard
            title="Suspended"
            query={suspended}
            icon={<StopOutlined />}
            color="#dc2626"
            onOpen={() => open('SUSPENDED')}
          />
        </Col>
      </Row>
    </>
  );
}

function QuickActions() {
  const navigate = useNavigate();
  const { hasPermission } = useAuth();
  return (
    <Card title="Quick actions" style={{ height: '100%' }}>
      <Space orientation="vertical" style={{ width: '100%' }}>
        {hasPermission('platform.tenant.create') && (
          <Button
            block
            icon={<ApartmentOutlined />}
            onClick={() => navigate('/platform/tenants/new')}
          >
            Register a tenant
          </Button>
        )}
        <Button block icon={<ProfileOutlined />} onClick={() => navigate('/platform/plans')}>
          Review plans
        </Button>
      </Space>
    </Card>
  );
}

export function HomePage() {
  const { user, hasPermission } = useAuth();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  if (!user) return null;
  const firstName = user.name.split(/\s+/)[0] ?? user.name;
  const justActivated = params.has('welcome');
  const platformViewer = user.userType === 'PLATFORM' && hasPermission('platform.tenant.view');

  return (
    <>
      <PageHeader
        title={`Welcome, ${firstName}`}
        subtitle={
          user.userType === 'PLATFORM'
            ? 'Here is how the platform is doing today.'
            : 'Your organisation workspace.'
        }
      />
      {justActivated && (
        <Alert
          type="success"
          showIcon
          closable
          role="status"
          style={{ marginBottom: 16 }}
          title="Your account is ready"
          description={`Next time, sign in with ${user.email ?? 'your email'} and your new password.`}
          onClose={() => setParams({}, { replace: true })}
        />
      )}
      {platformViewer && <PlatformOverview />}
      <Row gutter={[16, 16]} style={{ marginTop: platformViewer ? 16 : 0 }}>
        {platformViewer && (
          <Col xs={24} lg={12}>
            <QuickActions />
          </Col>
        )}
        <Col xs={24} lg={12}>
          <Card
            style={{ height: '100%' }}
            title="Your account"
            extra={
              user.userType === 'PLATFORM' && hasPermission('platform.tenant.view') ? (
                <Button type="link" onClick={() => navigate('/platform/tenants')}>
                  Tenants <ArrowRightOutlined />
                </Button>
              ) : undefined
            }
          >
            <Descriptions
              column={1}
              size="small"
              items={[
                {
                  key: 'type',
                  label: 'Account type',
                  children:
                    user.userType === 'PLATFORM' ? 'Platform (HRMS operator)' : 'Organisation user',
                },
                ...(user.email ? [{ key: 'email', label: 'Email', children: user.email }] : []),
                ...(user.tenantId
                  ? [
                      {
                        key: 'tenant',
                        label: 'Organisation ID',
                        children: (
                          <Typography.Text code copyable>
                            {user.tenantId}
                          </Typography.Text>
                        ),
                      },
                    ]
                  : []),
                {
                  key: 'roles',
                  label: 'Roles',
                  children: user.roles.length ? (
                    <Space size={[4, 4]} wrap>
                      {user.roles.map((r) => (
                        <Tag key={r}>{humanize(r)}</Tag>
                      ))}
                    </Space>
                  ) : (
                    'None'
                  ),
                },
                { key: 'perms', label: 'Permissions', children: user.permissions.length },
              ]}
            />
          </Card>
        </Col>
      </Row>
    </>
  );
}
