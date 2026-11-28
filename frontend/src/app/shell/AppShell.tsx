import {
  ApartmentOutlined,
  DashboardOutlined,
  DownOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuOutlined,
  MenuUnfoldOutlined,
  ProfileOutlined,
  SafetyCertificateOutlined,
  UserOutlined,
} from '@ant-design/icons';
import {
  Alert,
  Avatar,
  Button,
  Drawer,
  Dropdown,
  Flex,
  Grid,
  Layout,
  Menu,
  Space,
  Tag,
  Typography,
  theme,
  type MenuProps,
} from 'antd';
import { useEffect, useMemo, useState, type ReactNode } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '@/shared/auth/useAuth';
import { BrandMark } from '@/shared/ui/BrandMark';
import { humanize } from '@/shared/ui/format';
import { activeNavItem, visibleNavItems, type NavIcon, type NavItem } from './navigation';

const ICONS: Record<NavIcon, ReactNode> = {
  home: <DashboardOutlined />,
  tenants: <ApartmentOutlined />,
  plans: <ProfileOutlined />,
  status: <SafetyCertificateOutlined />,
};

const COLLAPSED_KEY = 'hrms.sider.collapsed';

function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const letters =
    parts.length > 1 ? [parts[0]?.[0], parts[parts.length - 1]?.[0]] : [parts[0]?.[0]];
  return letters.join('').toUpperCase() || '?';
}

function menuItems(items: NavItem[]): MenuProps['items'] {
  const sections = new Map<string, NavItem[]>();
  for (const item of items)
    sections.set(item.section, [...(sections.get(item.section) ?? []), item]);
  return [...sections.entries()].map(([section, entries]) => ({
    type: 'group' as const,
    key: `section-${section}`,
    label: section,
    children: entries.map((e) => ({ key: e.to, icon: ICONS[e.icon], label: e.label })),
  }));
}

function readCollapsed(): boolean {
  try {
    return localStorage.getItem(COLLAPSED_KEY) === '1';
  } catch {
    return false;
  }
}

/** Layout for every signed-in page: sidebar menu, top bar with the user menu, and the page. */
export function AppShell() {
  const { user, expired, login, logout } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const screens = Grid.useBreakpoint();
  const { token } = theme.useToken();
  const mobile = screens.md === false;
  const [collapsed, setCollapsed] = useState(readCollapsed);
  const [drawerOpen, setDrawerOpen] = useState(false);

  useEffect(() => setDrawerOpen(false), [location.pathname]);
  useEffect(() => {
    try {
      localStorage.setItem(COLLAPSED_KEY, collapsed ? '1' : '0');
    } catch {
      // a remembered sidebar is a convenience only
    }
  }, [collapsed]);

  const visible = useMemo(() => (user ? visibleNavItems(user) : []), [user]);
  if (!user) return null; // RequireAuth renders the shell only for a signed-in user

  const selected = activeNavItem(location.pathname, visible)?.to;
  const menu = (
    <Menu
      mode="inline"
      items={menuItems(visible)}
      selectedKeys={selected ? [selected] : []}
      onClick={({ key }) => navigate(key)}
      style={{ borderInlineEnd: 0 }}
      aria-label="Main"
    />
  );

  const userMenu: MenuProps['items'] = [
    {
      key: 'who',
      disabled: true,
      label: (
        <div style={{ lineHeight: 1.35, padding: '2px 0' }}>
          <Typography.Text strong>{user.name}</Typography.Text>
          <br />
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {user.email ?? (user.userType === 'PLATFORM' ? 'Platform user' : 'Organisation user')}
          </Typography.Text>
        </div>
      ),
    },
    { type: 'divider' },
    { key: 'home', icon: <UserOutlined />, label: 'My account', onClick: () => navigate('/') },
    { key: 'logout', icon: <LogoutOutlined />, label: 'Sign out', danger: true, onClick: logout },
  ];

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <a className="skip-link" href="#main">
        Skip to content
      </a>

      {mobile ? (
        <Drawer
          placement="left"
          open={drawerOpen}
          onClose={() => setDrawerOpen(false)}
          size={264}
          title={<BrandMark />}
          styles={{ body: { padding: '8px 0' } }}
        >
          <nav aria-label="Main">{menu}</nav>
        </Drawer>
      ) : (
        <Layout.Sider
          width={240}
          collapsedWidth={72}
          collapsed={collapsed}
          trigger={null}
          style={{
            borderInlineEnd: `1px solid ${token.colorBorderSecondary}`,
            position: 'sticky',
            top: 0,
            height: '100vh',
            overflow: 'auto',
          }}
        >
          <Flex
            align="center"
            justify={collapsed ? 'center' : 'flex-start'}
            style={{ height: 60, padding: collapsed ? 0 : '0 20px' }}
          >
            <BrandMark collapsed={collapsed} />
          </Flex>
          <nav aria-label="Main" style={{ paddingTop: 4 }}>
            {menu}
          </nav>
        </Layout.Sider>
      )}

      <Layout>
        <Layout.Header
          style={{
            position: 'sticky',
            top: 0,
            zIndex: 10,
            display: 'flex',
            alignItems: 'center',
            gap: 12,
            borderBottom: `1px solid ${token.colorBorderSecondary}`,
            lineHeight: 1.4,
          }}
        >
          <Button
            type="text"
            aria-label={mobile ? 'Open menu' : collapsed ? 'Expand menu' : 'Collapse menu'}
            aria-expanded={mobile ? drawerOpen : !collapsed}
            icon={
              mobile ? <MenuOutlined /> : collapsed ? <MenuUnfoldOutlined /> : <MenuFoldOutlined />
            }
            onClick={() => (mobile ? setDrawerOpen(true) : setCollapsed((c) => !c))}
          />
          {mobile && <BrandMark />}
          <Tag
            color={user.userType === 'PLATFORM' ? 'geekblue' : 'cyan'}
            style={{ marginInlineEnd: 0 }}
          >
            {user.userType === 'PLATFORM' ? 'Platform administration' : 'Organisation'}
          </Tag>
          <div style={{ flex: 1 }} />
          <Dropdown menu={{ items: userMenu }} trigger={['click']} placement="bottomRight">
            <Button type="text" style={{ height: 44, paddingInline: 8 }} aria-label="Account menu">
              <Space size={10}>
                <Avatar style={{ background: token.colorPrimary }} size={32}>
                  {initials(user.name)}
                </Avatar>
                {!mobile && (
                  <span style={{ textAlign: 'left', lineHeight: 1.2 }}>
                    <Typography.Text strong style={{ display: 'block' }}>
                      {user.name}
                    </Typography.Text>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      {user.roles[0] ? humanize(user.roles[0]) : 'User'}
                    </Typography.Text>
                  </span>
                )}
                <DownOutlined style={{ fontSize: 10, color: token.colorTextTertiary }} />
              </Space>
            </Button>
          </Dropdown>
        </Layout.Header>

        {expired && (
          <Alert
            type="warning"
            showIcon
            banner
            role="alert"
            title="Your session has expired. Sign in again to continue; you stay on this page."
            action={
              <Button size="small" type="primary" onClick={() => void login()}>
                Sign in again
              </Button>
            }
          />
        )}

        <Layout.Content
          id="main"
          tabIndex={-1}
          style={{
            padding: mobile ? 16 : 24,
            outline: 'none',
            width: '100%',
            maxWidth: 1440,
            margin: '0 auto',
          }}
        >
          <Outlet />
        </Layout.Content>
      </Layout>
    </Layout>
  );
}
