import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Form, Input, Modal, Popconfirm, Select, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json } from '../api/types'
import { useAuth, type Role } from '../auth/AuthContext'
import { ROLE_LABELS } from '../lib/auditLabels'
import { formatZoned } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'

export interface Account {
  id: number
  email: string
  fullName: string | null
  roles: Role[]
  enabled: boolean
  passwordChangeRequired: boolean
  lastLoginAt: string | null
}

const STAFF_ROLES: Role[] = ['DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT', 'SUPER_ADMIN']
const roleOptions = STAFF_ROLES.map((r) => ({ value: r, label: ROLE_LABELS[r] }))

/** Staff accounts, SUPER_ADMIN only (spec lát 22, 8). Students are not listed: they come from the import. */
export function AccountsPage() {
  const { user } = useAuth()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [editing, setEditing] = useState<Partial<Account> | null>(null)
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: () => api<Account[]>('/admin/accounts') })

  const act = useMutation({
    mutationFn: ({ id, what }: { id: number; what: 'lock' | 'unlock' | 'reset-password' }) =>
      api<Account>(`/admin/accounts/${id}/${what}`, { method: 'POST' }),
    onSuccess: (_, { what }) => {
      qc.invalidateQueries({ queryKey: ['accounts'] })
      if (what === 'reset-password') message.success('Đã gửi mật khẩu tạm tới email')
    },
    onError,
  })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Tài khoản" extra={<Button type="primary" onClick={() => setEditing({})}>Tạo tài khoản</Button>} />
      <QueryState query={accounts} errorText="Không tải được danh sách tài khoản.">
        {(data) => (
      <DataTable<Account>
        rowKey="id"
        dataSource={data}
        pagination={false}
        columns={[
          // Name over email in one cell: the table fits a 1366px laptop without dropping either (DESIGN.md 6).
          {
            title: 'Tài khoản', key: 'who', ellipsis: true,
            render: (_: unknown, a: Account) => (
              <>
                <div style={{ fontWeight: 500, overflow: 'hidden', textOverflow: 'ellipsis' }} title={a.fullName ?? undefined}>{a.fullName ?? '—'}</div>
                <Typography.Text type="secondary" ellipsis={{ tooltip: a.email }} style={{ fontSize: 13 }}>{a.email}</Typography.Text>
              </>
            ),
          },
          {
            title: 'Vai trò', dataIndex: 'roles',
            render: (roles: Role[]) => <Space size={4} wrap>{roles.map((r) => <StatusTag key={r} tone="neutral">{ROLE_LABELS[r]}</StatusTag>)}</Space>,
          },
          {
            title: 'Trạng thái',
            key: 'status',
            render: (_: unknown, a: Account) => (
              <Space size={4} wrap>
                {a.enabled ? <StatusTag tone="success">Đang mở</StatusTag> : <StatusTag tone="error">Đã khóa</StatusTag>}
                {a.passwordChangeRequired && <StatusTag tone="warning">Chờ đổi mật khẩu</StatusTag>}
              </Space>
            ),
          },
          { title: 'Đăng nhập gần nhất', dataIndex: 'lastLoginAt', width: 150, render: (t: string | null) => (t ? formatZoned(t, 'Asia/Ho_Chi_Minh') : 'Chưa') },
          {
            title: '',
            key: 'actions',
            width: 250, // Sửa, Khóa and Đặt lại mật khẩu on one line at 1366px
            render: (_: unknown, a: Account) => (
              <Space size={4} wrap>
                <Button size="small" onClick={() => setEditing(a)}>Sửa</Button>
                {a.enabled ? (
                  a.id !== user?.id && (
                    <Popconfirm title="Khóa tài khoản? Người này bị đăng xuất ngay trên mọi máy."
                      onConfirm={() => act.mutate({ id: a.id, what: 'lock' })}>
                      <Button size="small" danger>Khóa</Button>
                    </Popconfirm>
                  )
                ) : (
                  <Popconfirm title="Mở khóa tài khoản?" onConfirm={() => act.mutate({ id: a.id, what: 'unlock' })}>
                    <Button size="small">Mở khóa</Button>
                  </Popconfirm>
                )}
                <Popconfirm title="Gửi mật khẩu tạm mới tới email? Mật khẩu cũ thôi dùng được, người này bị đăng xuất."
                  onConfirm={() => act.mutate({ id: a.id, what: 'reset-password' })}>
                  <Button size="small">Đặt lại mật khẩu</Button>
                </Popconfirm>
              </Space>
            ),
          },
        ]}
      />
        )}
      </QueryState>
      <AccountFormModal account={editing} onClose={() => setEditing(null)} />
    </Space>
  )
}

function AccountFormModal({ account, onClose }: { account: Partial<Account> | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [form] = Form.useForm()
  const isNew = !account?.id

  const save = useMutation({
    mutationFn: (v: { email?: string; fullName: string; roles: Role[] }) =>
      isNew ? api('/admin/accounts', json('POST', v))
        : api(`/admin/accounts/${account!.id}`, json('PATCH', { fullName: v.fullName, roles: v.roles })),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['accounts'] })
      if (isNew) message.success('Đã tạo tài khoản và gửi mật khẩu tạm tới email')
      onClose()
    },
    onError,
  })

  return (
    <Modal
      title={isNew ? 'Tạo tài khoản' : `Sửa tài khoản ${account?.email ?? ''}`}
      open={account !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      confirmLoading={save.isPending}
      okText={isNew ? 'Tạo và gửi mật khẩu tạm' : 'Lưu'}
      destroyOnHidden
    >
      <Form form={form} layout="vertical" initialValues={account ?? {}} onFinish={(v) => save.mutate(v)}>
        <Form.Item name="email" label="Email" rules={[{ required: isNew, type: 'email', message: 'Nhập email hợp lệ' }]}
          extra={isNew ? 'Mật khẩu tạm được gửi tới địa chỉ này. Không sửa được sau khi tạo.' : undefined}>
          <Input disabled={!isNew} />
        </Form.Item>
        <Form.Item name="fullName" label="Họ tên" rules={[{ required: true, message: 'Nhập họ tên' }]}>
          <Input maxLength={100} />
        </Form.Item>
        <Form.Item name="roles" label="Vai trò" rules={[{ required: true, message: 'Chọn ít nhất một vai trò' }]}
          extra={isNew ? undefined : 'Đổi vai trò làm người này bị đăng xuất trên mọi máy.'}>
          <Select mode="multiple" options={roleOptions} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
