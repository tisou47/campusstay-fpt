import { App, Button, Drawer, Dropdown, Layout, Menu, Space } from 'antd'
import { useRef, useState } from 'react'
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

export interface NavGroup {
  label: string | null // null = items shown without a heading
  items: NavItem[]
}

// Lát 28: grouped by job, always open so a demo never needs an extra click. Names, routes and roles unchanged.
const NAV: NavGroup[] = [
  { label: null, items: [{ key: '/', label: 'Tổng quan', roles: [] }] },
  {
    label: 'Vận hành',
    items: [
      { key: '/front-desk', label: 'Quầy KTX', roles: [] },
      { key: '/tasks', label: 'Việc cần làm', roles: ['DORM_STAFF', 'DORM_MANAGER'] },
      { key: '/maintenance', label: 'Sửa chữa', roles: ['DORM_STAFF', 'DORM_MANAGER', 'SUPER_ADMIN'] },
      { key: '/staffing', label: 'Nhân viên và lịch trực', roles: ['DORM_STAFF', 'DORM_MANAGER', 'SUPER_ADMIN'] },
      { key: '/room-checks', label: 'Kiểm tra phòng', roles: ['DORM_STAFF', 'DORM_MANAGER'] },
      { key: '/room-changes', label: 'Đổi phòng', roles: ['DORM_MANAGER'] },
      { key: '/terminations', label: 'Buộc rời', roles: ['DORM_STAFF', 'DORM_MANAGER'] },
      { key: '/announcements', label: 'Bảng tin', roles: ['DORM_MANAGER'] },
      { key: '/family-days', label: 'Ngày gia đình', roles: ['DORM_MANAGER'] },
      { key: '/students', label: 'Sinh viên', roles: [] },
      { key: '/students/erasure-requests', label: 'Yêu cầu xóa dữ liệu', roles: ['DORM_MANAGER'] },
    ],
  },
  {
    label: 'Phòng và kỳ',
    items: [
      { key: '/buildings', label: 'Tòa nhà', roles: [] },
      { key: '/room-types', label: 'Loại phòng', roles: [] },
      { key: '/rooms', label: 'Phòng', roles: [] },
      { key: '/room-assets', label: 'Tài sản phòng', roles: ['DORM_STAFF', 'DORM_MANAGER'] },
      { key: '/terms', label: 'Kỳ học', roles: [] },
    ],
  },
  {
    label: 'Tiền',
    items: [
      { key: '/payments', label: 'Thanh toán', roles: [] },
      { key: '/debts', label: 'Công nợ', roles: ['DORM_MANAGER', 'ACCOUNTANT'] },
      { key: '/forecast', label: 'Dự báo kỳ tới', roles: ['DORM_MANAGER', 'ACCOUNTANT'] },
      { key: '/utility-readings', label: 'Chỉ số điện nước', roles: [] },
      { key: '/utility-periods', label: 'Chốt điện nước', roles: [] },
    ],
  },
  {
    label: 'Hệ thống',
    items: [
      { key: '/survey-questions', label: 'Câu hỏi khảo sát', roles: [] },
      { key: '/inspection-items', label: 'Danh mục tài sản', roles: [] },
      { key: '/settings', label: 'Cấu hình', roles: [] },
      { key: '/audit-log', label: 'Nhật ký kiểm toán', roles: ['DORM_MANAGER', 'SUPER_ADMIN'] },
      { key: '/accounts', label: 'Tài khoản', roles: ['SUPER_ADMIN'] },
    ],
  },
]

/** The groups a user may see; a group left with no item loses its heading too. */
export function visibleGroups(roles: Role[], groups: NavGroup[] = NAV): NavGroup[] {
  return groups
    .map((g) => ({ ...g, items: g.items.filter((n) => n.roles.length === 0 || n.roles.some((r) => roles.includes(r))) }))
    .filter((g) => g.items.length > 0)
}

export function StaffLayout() {
  const { user, logout, logoutAll } = useAuth()
  const { modal } = App.useApp()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  // /terms/5 highlights "Kỳ học".
  const selected = NAV.flatMap((g) => g.items.map((n) => n.key)).filter((k) => pathname === k || pathname.startsWith(k + '/')).pop() ?? '/'
  // Below md the menu folds away so a phone never scrolls sideways (spec gđ2 5.3).
  const [narrow, setNarrow] = useState(false)
  const [open, setOpen] = useState(false)
  const groups = visibleGroups(user?.roles ?? [])
  const buttonRef = useRef<HTMLButtonElement>(null)
  const nav = (
    <nav id="menu-chinh" aria-label="Menu chính">
      <Logo />
      <Menu
        mode="inline"
        selectedKeys={[selected]}
        items={groups.flatMap((g) => {
          const items = g.items.map((n) => ({ key: n.key, label: n.label }))
          return g.label ? [{ type: 'group' as const, key: g.label, label: g.label, children: items }] : items
        })}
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
          afterOpenChange={(o) => { if (!o) buttonRef.current?.focus() }}
          styles={{ body: { padding: 0 } }}>
          {nav}
        </Drawer>
      )}
      <Layout style={{ minWidth: 0 }}>
        <DemoClockBar editable={!!user?.roles.some((r) => r === 'DORM_MANAGER' || r === 'SUPER_ADMIN')} />
        <Layout.Header className="cs-top">
          {narrow && (
            <Button ref={buttonRef} type="text" icon={<MenuOutlined />} aria-label={open ? 'Đóng menu' : 'Mở menu'}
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
