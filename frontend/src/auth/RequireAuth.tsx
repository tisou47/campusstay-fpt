import { Button, Result, Spin } from 'antd'
import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from './AuthContext'

export function RequireAuth({ children }: { children: ReactNode }) {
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
  return children
}
