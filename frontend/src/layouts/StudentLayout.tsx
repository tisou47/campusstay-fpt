import { BellOutlined, FileTextOutlined, FormOutlined, HomeOutlined, IdcardOutlined, KeyOutlined, ProfileOutlined } from '@ant-design/icons'
import { Badge, Button, ConfigProvider, Grid, Layout, Menu } from 'antd'
import { useEffect } from 'react'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { DemoClockBar } from '../components/DemoClockBar'
import { Logo } from '../components/ui/Logo'
import { useNotices } from '../lib/notices'

const NAV = [
  { key: '/student', label: 'Trang chủ', icon: <HomeOutlined /> },
  { key: '/student/registration', label: 'Đăng ký phòng', icon: <FormOutlined /> },
  { key: '/student/room', label: 'Phòng của tôi', icon: <KeyOutlined /> },
  { key: '/student/invoices', label: 'Hóa đơn', icon: <FileTextOutlined /> },
  { key: '/student/profile', label: 'Hồ sơ', icon: <IdcardOutlined /> },
  { key: '/student/survey', label: 'Khảo sát', icon: <ProfileOutlined /> },
]

/** Student portal: a top menu from 768px; below that a bottom bar within thumb reach, every page one tap away (lát 29). */
export function StudentLayout() {
  const { logout } = useAuth()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const { md } = Grid.useBreakpoint()
  const { unread } = useNotices()
  // The bottom bar is reachable mid-page: a new page must still open at its top.
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])

  return (
    // Spec lát 29: on a phone every control is 44px tall, dialogs included (they render outside this layout).
    // 16px input text: iOS zooms the page when a smaller field takes focus.
    <ConfigProvider theme={md ? undefined : {
      token: { controlHeight: 44, controlHeightSM: 44 },
      components: { Input: { inputFontSize: 16 }, InputNumber: { inputFontSize: 16 } },
    }}>
      <Layout className="cs-student" style={{ minHeight: '100vh' }}>
        <DemoClockBar editable={false} />
        <Layout.Header className="cs-top" style={{ gap: 8, padding: '0 12px' }}>
          <Logo />
          {md ? (
            <Menu
              aria-label="Menu chính"
              mode="horizontal"
              selectedKeys={[pathname]}
              items={NAV.map(({ key, label }) => ({ key, label }))}
              onClick={(e) => navigate(e.key)}
              style={{ flex: 1, minWidth: 0, borderBottom: 'none' }}
            />
          ) : (
            <div style={{ flex: 1 }} />
          )}
          <Badge count={unread} size="small" offset={[-6, 6]}>
            <Button type="text" icon={<BellOutlined />} onClick={() => navigate('/student/notifications')}
              aria-label={unread > 0 ? `Thông báo, ${unread} chưa đọc` : 'Thông báo'} />
          </Badge>
          <Button onClick={logout}>Đăng xuất</Button>
        </Layout.Header>
        <Layout.Content className="cs-content" style={{ maxWidth: 720, width: '100%', margin: '0 auto' }}>
          <Outlet />
        </Layout.Content>
        {!md && (
          <nav aria-label="Menu chính" className="cs-bottom-nav">
            {NAV.map((n) => (
              <button key={n.key} type="button" aria-current={pathname === n.key ? 'page' : undefined} onClick={() => navigate(n.key)}>
                <span aria-hidden="true">{n.icon}</span>
                {n.label}
              </button>
            ))}
          </nav>
        )}
      </Layout>
    </ConfigProvider>
  )
}
