import { App, Button, Drawer, Dropdown, Layout, Menu, Space } from 'antd'
import { useState } from 'react'
import { MenuOutlined } from '@ant-design/icons'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth, type Role } from '../auth/AuthContext'
import { DemoClockBar } from '../components/DemoClockBar'
import { Logo } from '../components/ui/Logo'

interface NavItem {
  key: string
  label: string
  roles: Role[] // empty = every logged-in staff member
}

// Later slices add their screens here.
const NAV: NavItem[] = [
  { key: '/', label: 'Tổng quan', roles: [] },
  { key: '/buildings', label: 'Tòa nhà', roles: [] },
  { key: '/room-types', label: 'Loại phòng', roles: [] },
  { key: '/rooms', label: 'Phòng', roles: [] },
  { key: '/terms', label: 'Kỳ học', roles: [] },
  { key: '/front-desk', label: 'Quầy KTX', roles: [] },
  { key: '/tasks', label: 'Việc cần làm', roles: ['DORM_STAFF', 'DORM_MANAGER'] },
  { key: '/students', label: 'Sinh viên', roles: [] },
  { key: '/payments', label: 'Thanh toán', roles: [] },
  { key: '/debts', label: 'Công nợ', roles: ['DORM_MANAGER', 'ACCOUNTANT'] },
  { key: '/utility-readings', label: 'Chỉ số điện nước', roles: [] },
  { key: '/utility-periods', label: 'Chốt điện nước', roles: [] },
  { key: '/survey-questions', label: 'Câu hỏi khảo sát', roles: [] },
  { key: '/inspection-items', label: 'Danh mục tài sản', roles: [] },
  { key: '/settings', label: 'Cấu hình', roles: [] },
  { key: '/audit-log', label: 'Nhật ký kiểm toán', roles: ['DORM_MANAGER', 'SUPER_ADMIN'] },
  { key: '/accounts', label: 'Tài khoản', roles: ['SUPER_ADMIN'] },
]

export function StaffLayout() {
  const { user, logout, logoutAll } = useAuth()
  const { modal } = App.useApp()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  // /terms/5 highlights "Kỳ học".
  const selected = NAV.map((n) => n.key).filter((k) => pathname === k || pathname.startsWith(k + '/')).pop() ?? '/'
  // Below md the menu folds away so a phone never scrolls sideways (spec gđ2 5.3).
  const [narrow, setNarrow] = useState(false)
  const [open, setOpen] = useState(false)
  const items = NAV.filter((n) => n.roles.length === 0 || n.roles.some((r) => user?.roles.includes(r)))
  const nav = (
    <nav id="menu-chinh" aria-label="Menu chính">
      <Logo />
      <Menu
        mode="inline"
        selectedKeys={[selected]}
        items={items.map((n) => ({ key: n.key, label: n.label }))}
        onClick={(e) => { navigate(e.key); setOpen(false) }}
      />
    </nav>
  )

  return (
    <Layout style={{ minHeight: '100vh' }}>
      {/* Wide: the menu sits in the sider. Narrow: the sider is empty and the menu opens in a drawer, which moves focus
          into it, closes on Esc and overlays the page instead of squeezing it. antd's own fold trigger is a span the keyboard
          cannot reach, so the header has a real button instead. */}
      <Layout.Sider theme="light" width={220} className="cs-side" breakpoint="md" collapsedWidth={0} trigger={null}
        collapsed={narrow} onBreakpoint={(broken) => { setNarrow(broken); setOpen(false) }}>
        {!narrow && nav}
      </Layout.Sider>
      {narrow && (
        <Drawer placement="left" size={240} open={open} onClose={() => setOpen(false)} closable={false}
          styles={{ body: { padding: 0 } }}>
          {nav}
        </Drawer>
      )}
      <Layout style={{ minWidth: 0 }}>
        <DemoClockBar editable={!!user?.roles.some((r) => r === 'DORM_MANAGER' || r === 'SUPER_ADMIN')} />
        <Layout.Header className="cs-top">
          {narrow && (
            <Button type="text" icon={<MenuOutlined />} aria-label={open ? 'Đóng menu' : 'Mở menu'}
              aria-expanded={open} aria-controls="menu-chinh" onClick={() => setOpen(!open)} style={{ marginRight: 'auto', flex: 'none' }} />
          )}
          <Space style={{ minWidth: 0 }} classNames={{ item: 'cs-top-item' }}>
            <Dropdown
              trigger={['click']}
              menu={{
                items: [
                  { key: 'password', label: 'Đổi mật khẩu', onClick: () => navigate('/change-password') },
                  {
                    key: 'everywhere',
                    label: 'Đăng xuất mọi máy',
                    onClick: () => modal.confirm({
                      title: 'Đăng xuất khỏi mọi máy?',
                      content: 'Mọi phiên đăng nhập của tài khoản này, kể cả máy này, sẽ kết thúc ngay.',
                      okText: 'Đăng xuất mọi máy',
                      onOk: async () => {
                        await logoutAll()
                        navigate('/login', { replace: true })
                      },
                    }),
                  },
                ],
              }}
            >
              {/* A long email is cut with "…" on a phone so the header never pushes the menu button off screen. */}
              <Button type="text" className="cs-email" title={user?.email}><span>{user?.email}</span></Button>
            </Dropdown>
            <Button onClick={logout}>Đăng xuất</Button>
          </Space>
        </Layout.Header>
        <Layout.Content className="cs-content">
          <Outlet />
        </Layout.Content>
      </Layout>
    </Layout>
  )
}
