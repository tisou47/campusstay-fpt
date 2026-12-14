import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button, Form, Input, InputNumber, Modal, Popconfirm, Select, Space, Switch } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { StatusTag } from '../components/ui/StatusTag'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type InspectionItem } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { formatVnd, moneyInput } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { CODE_RULE } from './BuildingsPage'

/** Inspection catalog: every active item must be ticked on check-in/out records. Records keep the price of their day. */
const SCOPES = [{ value: 'PERSONAL', label: 'Cá nhân' }, { value: 'SHARED', label: 'Dùng chung' }]

export function InspectionItemsPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const qc = useQueryClient()
  const onError = useApiError()
  const [editing, setEditing] = useState<Partial<InspectionItem> | null>(null)
  const [form] = Form.useForm()
  const { data, isLoading } = useQuery({ queryKey: ['inspection-items'], queryFn: () => api<InspectionItem[]>('/admin/inspection-items') })
  const done = () => qc.invalidateQueries({ queryKey: ['inspection-items'] })
  const save = useMutation({
    mutationFn: (v: Partial<InspectionItem>) =>
      editing?.id ? api(`/admin/inspection-items/${editing.id}`, json('PUT', v)) : api('/admin/inspection-items', json('POST', v)),
    onSuccess: () => {
      setEditing(null)
      done()
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: (id: number) => api(`/admin/inspection-items/${id}`, { method: 'DELETE' }),
    onSuccess: done,
    onError,
  })
  const open = (i: Partial<InspectionItem>) => {
    setEditing(i)
    form.setFieldsValue({ code: '', name: '', sortOrder: (data?.length ?? 0) + 1, damagePrice: 0, active: true, scope: 'PERSONAL', category: '', ...i })
  }
  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Danh mục tài sản" extra={canEdit && <Button type="primary" onClick={() => open({})}>Thêm mục</Button>} />
      <DataTable rowKey="id" loading={isLoading} dataSource={data} pagination={false}
        columns={[
          { title: 'Thứ tự', dataIndex: 'sortOrder' },
          { title: 'Mã', dataIndex: 'code' },
          { title: 'Tên', dataIndex: 'name' },
          { title: 'Nhóm', dataIndex: 'category' },
          { title: 'Phạm vi', dataIndex: 'scope', render: (s: string) => SCOPES.find((x) => x.value === s)?.label },
          { title: 'Giá bồi thường', dataIndex: 'damagePrice', align: 'right', render: formatVnd },
          { title: 'Trạng thái', dataIndex: 'active', render: (a: boolean) => (a ? <StatusTag tone="success">Đang dùng</StatusTag> : <StatusTag tone="neutral">Vô hiệu hóa</StatusTag>) },
          ...(canEdit
            ? [{
                title: '',
                key: 'actions',
                render: (_: unknown, i: InspectionItem) => (
                  <Space>
                    <Button size="small" onClick={() => open(i)}>Sửa</Button>
                    <Popconfirm title={`Xóa mục ${i.name}?`} onConfirm={() => remove.mutate(i.id)}>
                      <Button size="small" danger>Xóa</Button>
                    </Popconfirm>
                  </Space>
                ),
              }]
            : []),
        ]} />
      <Modal title={editing?.id ? 'Sửa mục' : 'Thêm mục'} open={editing !== null} onCancel={() => setEditing(null)}
        onOk={() => form.submit()} confirmLoading={save.isPending} destroyOnHidden>
        <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
          <Form.Item name="code" label="Mã" rules={[CODE_RULE, { required: true, message: 'Cần nhập mã' }]}><Input maxLength={30} /></Form.Item>
          <Form.Item name="name" label="Tên" rules={[{ required: true, whitespace: true, message: 'Cần nhập tên' }]}><Input maxLength={100} /></Form.Item>
          <Form.Item name="category" label="Nhóm" rules={[{ required: true, whitespace: true, message: 'Cần nhập nhóm' }]}><Input maxLength={50} /></Form.Item>
          <Form.Item name="scope" label="Phạm vi" rules={[{ required: true }]}><Select options={SCOPES} style={{ width: 200 }} /></Form.Item>
          <Form.Item name="sortOrder" label="Thứ tự hiển thị" rules={[{ required: true }]}><InputNumber min={0} max={9999} /></Form.Item>
          <Form.Item name="damagePrice" label="Giá bồi thường khi hỏng/mất (VNĐ)" extra="Sửa giá không đổi các biên bản đã lập." rules={[{ required: true }]}>
            <InputNumber<number> min={0} style={{ width: 200 }} {...moneyInput} />
          </Form.Item>
          <Form.Item name="active" label="Đang dùng" valuePropName="checked"><Switch /></Form.Item>
        </Form>
      </Modal>
    </Space>
  )
}
