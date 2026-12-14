import { Alert, Button, Card, Form, Input, Space, Typography } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

const MIN_LENGTH = 10

interface Values {
  current: string
  next: string
  again: string
}

/** Opened from the user menu, or forced after logging in with a temporary password (spec lát 22, 3.2). */
export function ChangePasswordPage() {
  const { user, changePassword, logout } = useAuth()
  const navigate = useNavigate()
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const forced = !!user?.passwordChangeRequired

  async function submit(v: Values) {
    setSaving(true)
    setError(null)
    try {
      await changePassword(v.current, v.next)
      navigate('/', { replace: true })
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Không kết nối được máy chủ')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Card style={{ maxWidth: 440, margin: '64px auto' }}>
      <Typography.Title level={1} style={{ margin: '0 0 16px', fontSize: 22 }}>Đổi mật khẩu</Typography.Title>
      <Space orientation="vertical" style={{ width: '100%' }}>
        {forced && <Alert type="info" showIcon title="Bạn đang dùng mật khẩu tạm. Hãy đặt mật khẩu mới để tiếp tục." />}
        {error && <Alert type="error" showIcon title={error} />}
        <Form<Values> layout="vertical" onFinish={submit} requiredMark={false}>
          <Form.Item name="current" label={forced ? 'Mật khẩu tạm (trong email)' : 'Mật khẩu hiện tại'}
            rules={[{ required: true, message: 'Nhập mật khẩu hiện tại' }]}>
            <Input.Password autoComplete="current-password" />
          </Form.Item>
          <Form.Item name="next" label="Mật khẩu mới" extra={`Ít nhất ${MIN_LENGTH} ký tự, khác email và mật khẩu hiện tại.`}
            rules={[{ required: true, message: 'Nhập mật khẩu mới' },
              { min: MIN_LENGTH, message: `Mật khẩu mới cần ít nhất ${MIN_LENGTH} ký tự` }]}>
            <Input.Password autoComplete="new-password" />
          </Form.Item>
          <Form.Item name="again" label="Nhập lại mật khẩu mới" dependencies={['next']}
            rules={[{ required: true, message: 'Nhập lại mật khẩu mới' },
              ({ getFieldValue }) => ({
                validator: (_, value) => (!value || value === getFieldValue('next')
                  ? Promise.resolve() : Promise.reject(new Error('Hai mật khẩu mới không khớp'))),
              })]}>
            <Input.Password autoComplete="new-password" />
          </Form.Item>
          <Space>
            <Button type="primary" htmlType="submit" loading={saving}>Đổi mật khẩu</Button>
            {forced ? <Button onClick={logout}>Đăng xuất</Button> : <Button onClick={() => navigate(-1)}>Quay lại</Button>}
          </Space>
        </Form>
      </Space>
    </Card>
  )
}
