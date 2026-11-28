import { ApartmentOutlined, LockOutlined, SafetyOutlined, TeamOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Col, Flex, Grid, Row, Space, Typography, theme } from 'antd';
import { useState } from 'react';
import { useAuth } from '@/shared/auth/useAuth';
import { BrandMark } from '@/shared/ui/BrandMark';

const POINTS = [
  { icon: <TeamOutlined />, text: 'People, payroll and attendance in one place' },
  { icon: <ApartmentOutlined />, text: 'Each organisation sees only its own data' },
  { icon: <SafetyOutlined />, text: 'Single sign-on, audit trail and role-based access' },
];

export function SignInPage({ error }: { error?: string }) {
  const { login } = useAuth();
  const { token } = theme.useToken();
  const screens = Grid.useBreakpoint();
  const [starting, setStarting] = useState(false);
  const [startError, setStartError] = useState<string | null>(null);

  const signIn = () => {
    setStarting(true);
    setStartError(null);
    // On success the browser leaves the page; only a failure comes back here.
    login().catch(() => {
      setStarting(false);
      setStartError('Could not start sign-in. Please try again.');
    });
  };
  const message = startError ?? error;

  return (
    <main>
      <Row style={{ minHeight: '100vh', background: token.colorBgLayout }}>
        {screens.lg && (
          <Col
            lg={11}
            style={{
              background: `linear-gradient(160deg, ${token.colorPrimary} 0%, #4a3fb8 100%)`,
              color: '#fff',
              padding: '56px 64px',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
            }}
          >
            <BrandMark size="large" inverted />
            <div>
              <Typography.Title
                style={{ color: '#fff', fontSize: 34, lineHeight: 1.25, marginBottom: 16 }}
              >
                Everything your people
                <br />
                team needs, in one place.
              </Typography.Title>
              <Space orientation="vertical" size={14}>
                {POINTS.map((p) => (
                  <Space key={p.text} size={12} style={{ fontSize: 15, opacity: 0.92 }}>
                    <span style={{ fontSize: 18 }}>{p.icon}</span>
                    {p.text}
                  </Space>
                ))}
              </Space>
            </div>
            <Typography.Text style={{ color: 'rgba(255,255,255,0.7)' }}>
              © {new Date().getFullYear()} HRMS
            </Typography.Text>
          </Col>
        )}
        <Col xs={24} lg={13}>
          <Flex align="center" justify="center" style={{ minHeight: '100vh', padding: 24 }}>
            <Card style={{ width: '100%', maxWidth: 400 }} styles={{ body: { padding: 32 } }}>
              {!screens.lg && (
                <div style={{ marginBottom: 24 }}>
                  <BrandMark size="large" />
                </div>
              )}
              <Typography.Title level={3} style={{ marginTop: 0 }}>
                Sign in to HRMS
              </Typography.Title>
              <Typography.Paragraph type="secondary">
                Use your work email and password.
              </Typography.Paragraph>
              {message && (
                <Alert
                  type="error"
                  showIcon
                  title={message}
                  role="alert"
                  style={{ marginBottom: 16 }}
                />
              )}
              <Button
                type="primary"
                size="large"
                block
                icon={<LockOutlined />}
                loading={starting}
                onClick={signIn}
              >
                {starting ? 'Redirecting…' : 'Sign in'}
              </Button>
              <Typography.Paragraph
                type="secondary"
                style={{ fontSize: 12, marginTop: 16, marginBottom: 0 }}
              >
                New here? Your administrator sends you an invitation email to set your password.
              </Typography.Paragraph>
            </Card>
          </Flex>
        </Col>
      </Row>
    </main>
  );
}
