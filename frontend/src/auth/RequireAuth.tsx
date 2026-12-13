import { Button, Result, Spin } from 'antd'
import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { homeOf } from '../lib/area'
import { useAuth } from './AuthContext'

/** `area` is who the screens are for: a student on a staff screen goes to /student, and the other way round. */
export function RequireAuth({ area, children }: { area: 'staff' | 'student'; children: ReactNode }) {
  const { user, loading, unreachable } = useAuth()
  const location = useLocation()
  if (loading) return <Spin fullscreen />
  if (unreachable)
    return (
      <Result
        status="warning"
        title="Không kết nối được máy chủ"
        subTitle="Phiên đăng nhập vẫn được giữ. Vui lòng thử lại."
        extra={<Button onClick={() => window.location.reload()}>Thử lại</Button>}
      />
    )
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  // A temporary password opens nothing but the change-password screen (the server refuses the rest anyway).
  if (user.passwordChangeRequired && location.pathname !== '/change-password') return <Navigate to="/change-password" replace />
  const home = homeOf(user)
  if ((area === 'student') !== (home === '/student')) return <Navigate to={home} replace />
  return children
}
