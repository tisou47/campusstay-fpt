import { Card, Tag, Typography } from 'antd'
import { useAuth } from '../auth/AuthContext'

export function HomePage() {
  const { user } = useAuth()
  return (
    <Card>
      <Typography.Title level={4} style={{ marginTop: 0 }}>
        Xin chào, {user?.email}
      </Typography.Title>
      <Typography.Paragraph>
        Vai trò:{' '}
        {user?.roles.map((r) => (
          <Tag key={r}>{r}</Tag>
        ))}
      </Typography.Paragraph>
    </Card>
  )
}
