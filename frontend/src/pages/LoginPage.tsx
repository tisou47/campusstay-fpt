import { Alert, Button, Card, Form, Input, Tabs, Typography } from 'antd'
import { useEffect, useState } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { ApiErrorResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { Logo } from '../components/ui/Logo'
import { homeOf } from '../lib/area'
import { colors } from '../theme'

const RESEND_SECONDS = 60

function errorText(e: unknown): string {
  return e instanceof ApiErrorResponse ? e.message : 'Không kết nối được máy chủ'
}

export function LoginPage() {
  const { user } = useAuth()
  const from = (useLocation().state as { from?: string } | null)?.from
  if (user) return <Navigate to={from ?? homeOf(user)} replace />

  return (
    <div style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', background: colors.page, padding: 16 }}>
      <Card style={{ width: 380, maxWidth: '100%' }}>
        <Logo />
        <Typography.Title level={1} style={{ margin: '16px 0 4px', fontSize: 22 }}>Đăng nhập</Typography.Title>
        <Tabs
          items={[
            { key: 'student', label: 'Sinh viên', children: <StudentLogin from={from} /> },
            { key: 'staff', label: 'Nhân viên', children: <StaffLogin from={from} /> },
          ]}
        />
      </Card>
    </div>
  )
}

function StudentLogin({ from }: { from?: string }) {
  const { requestOtp, verifyOtp } = useAuth()
  const navigate = useNavigate()
  const [studentCode, setStudentCode] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [countdown, setCountdown] = useState(0)

  useEffect(() => {
    if (countdown <= 0) return
    const t = setTimeout(() => setCountdown(countdown - 1), 1000)
    return () => clearTimeout(t)
  }, [countdown])

  async function send(code: string) {
    setError(null)
    setBusy(true)
    try {
      await requestOtp(code)
      setStudentCode(code)
      setNotice('Nếu MSSV hợp lệ, mã đăng nhập đã được gửi tới email trường của bạn. Mã có hiệu lực 5 phút.')
      setCountdown(RESEND_SECONDS)
    } catch (e) {
      setError(errorText(e))
    } finally {
      setBusy(false)
    }
  }

  async function verify(values: { code: string }) {
    setError(null)
    setBusy(true)
    try {
      await verifyOtp(studentCode!, values.code)
      navigate(from ?? '/student', { replace: true })
    } catch (e) {
      setError(errorText(e))
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      {error && <Alert type="error" title={error} showIcon style={{ marginBottom: 16 }} />}
      {!studentCode ? (
        <Form layout="vertical" requiredMark={false} onFinish={(v: { studentCode: string }) => send(v.studentCode.trim().toUpperCase())}>
          <Form.Item label="MSSV" name="studentCode" rules={[{ required: true, whitespace: true, message: 'Nhập MSSV' }]}>
            <Input autoFocus placeholder="SE180123" autoComplete="username" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={busy}>
            Gửi mã
          </Button>
        </Form>
      ) : (
        <Form layout="vertical" requiredMark={false} onFinish={verify}>
          {notice && <Alert type="info" title={notice} showIcon style={{ marginBottom: 16 }} />}
          <Form.Item label={`Mã 6 số cho ${studentCode}`} name="code"
            rules={[{ required: true, pattern: /^\d{6}$/, message: 'Mã gồm 6 chữ số' }]}>
            {/* numeric: điện thoại giữ bàn phím số khi chuyển ô; one-time-code: gợi ý mã từ thư/tin nhắn */}
            <Input.OTP length={6} autoFocus inputMode="numeric" autoComplete="one-time-code" />
          </Form.Item>
          <Button type="primary" htmlType="submit" block loading={busy}>
            Đăng nhập
          </Button>
          <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: 12 }}>
            <Button type="link" style={{ padding: 0 }} onClick={() => { setStudentCode(null); setError(null) }}>
              Đổi MSSV
            </Button>
            <Button type="link" style={{ padding: 0 }} disabled={countdown > 0 || busy} onClick={() => send(studentCode)}>
              {countdown > 0 ? `Gửi lại (${countdown}s)` : 'Gửi lại'}
            </Button>
          </div>
        </Form>
      )}
    </>
  )
}

function StaffLogin({ from }: { from?: string }) {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function onFinish(values: { email: string; password: string }) {
    setError(null)
    setSubmitting(true)
    try {
      await login(values.email, values.password)
      navigate(from ?? '/', { replace: true })
    } catch (e) {
      setError(errorText(e))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      {error && <Alert type="error" title={error} showIcon style={{ marginBottom: 16 }} />}
      <Form layout="vertical" onFinish={onFinish} requiredMark={false}>
        <Form.Item label="Email" name="email" rules={[{ required: true, message: 'Nhập email' }]}>
          <Input autoComplete="username" />
        </Form.Item>
        <Form.Item label="Mật khẩu" name="password" rules={[{ required: true, message: 'Nhập mật khẩu' }]}>
          <Input.Password autoComplete="current-password" />
        </Form.Item>
        <Button type="primary" htmlType="submit" block loading={submitting}>
          Đăng nhập
        </Button>
      </Form>
    </>
  )
}
