import { Button, Layout, Menu, Space, Typography } from 'antd'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth, type Role } from '../auth/AuthContext'

interface NavItem {
  key: string
  label: string
  roles: Role[] // empty = every logged-in staff member
}

// Later slices add their screens here.
const NAV: NavItem[] = [{ key: '/', label: 'Tổng quan', roles: [] }]

export function StaffLayout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const items = NAV.filter((n) => n.roles.length === 0 || n.roles.some((r) => user?.roles.includes(r)))

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Layout.Sider theme="light" width={220}>
        <Typography.Title level={4} style={{ padding: '16px 24px', margin: 0 }}>
          CampusStay
        </Typography.Title>
        <Menu
          mode="inline"
          selectedKeys={[pathname]}
          items={items.map((n) => ({ key: n.key, label: n.label }))}
          onClick={(e) => navigate(e.key)}
        />
      </Layout.Sider>
      <Layout>
        <Layout.Header style={{ background: '#fff', display: 'flex', justifyContent: 'flex-end' }}>
          <Space>
            <Typography.Text>{user?.email}</Typography.Text>
            <Button onClick={logout}>Đăng xuất</Button>
          </Space>
        </Layout.Header>
        <Layout.Content style={{ padding: 24 }}>
          <Outlet />
        </Layout.Content>
      </Layout>
    </Layout>
  )
}
