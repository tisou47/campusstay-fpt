import { Button, Layout, Menu, Typography } from 'antd'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { DemoClockBar } from '../components/DemoClockBar'

const NAV = [
  { key: '/student', label: 'Trang chủ' },
  { key: '/student/registration', label: 'Đăng ký phòng' },
  { key: '/student/room', label: 'Phòng của tôi' },
  { key: '/student/invoices', label: 'Hóa đơn' },
  { key: '/student/profile', label: 'Hồ sơ' },
  { key: '/student/survey', label: 'Khảo sát' },
]

/** Student portal: a top bar that also works on a phone. */
export function StudentLayout() {
  const { logout } = useAuth()
  const navigate = useNavigate()
  const { pathname } = useLocation()

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <DemoClockBar editable={false} />
      <Layout.Header style={{ background: '#fff', display: 'flex', alignItems: 'center', gap: 8, padding: '0 12px' }}>
        <Typography.Text strong style={{ whiteSpace: 'nowrap' }}>
          CampusStay
        </Typography.Text>
        <Menu
          mode="horizontal"
          selectedKeys={[pathname]}
          items={NAV}
          onClick={(e) => navigate(e.key)}
          style={{ flex: 1, minWidth: 0, borderBottom: 'none' }}
        />
        <Button size="small" onClick={logout}>
          Đăng xuất
        </Button>
      </Layout.Header>
      <Layout.Content style={{ padding: 16, maxWidth: 720, width: '100%', margin: '0 auto' }}>
        <Outlet />
      </Layout.Content>
    </Layout>
  )
}
