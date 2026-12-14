import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button, Form, Input, Modal, Popconfirm, Space, Switch } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type Building } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { useApiError } from '../lib/useApiError'

const CODE_RULE = { pattern: /^[A-Z0-9_-]{1,30}$/, message: 'Chữ HOA không dấu, số, _ và -' }

export function BuildingsPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const qc = useQueryClient()
  const onError = useApiError()
  const [editing, setEditing] = useState<Partial<Building> | null>(null)
  const [form] = Form.useForm()
  const buildings = useQuery({ queryKey: ['buildings'], queryFn: () => api<Building[]>('/admin/buildings') })

  const save = useMutation({
    mutationFn: (values: Partial<Building>) =>
      editing?.id
        ? api(`/admin/buildings/${editing.id}`, json('PUT', values))
        : api('/admin/buildings', json('POST', values)),
    onSuccess: () => {
      setEditing(null)
      qc.invalidateQueries({ queryKey: ['buildings'] })
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: (id: number) => api(`/admin/buildings/${id}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['buildings'] }),
    onError,
  })

  function open(b: Partial<Building>) {
    setEditing(b)
    form.setFieldsValue({ code: '', name: '', note: '', active: true, ...b })
  }

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Tòa nhà" extra={canEdit && <Button type="primary" onClick={() => open({})}>Thêm tòa</Button>} />
      <QueryState query={buildings} errorText="Không tải được danh sách tòa nhà." isEmpty={(d) => d.length === 0} empty="Chưa có tòa nào. Bấm Thêm tòa để bắt đầu.">
        {(data) => (
      <DataTable<Building>
        rowKey="id"
        dataSource={data}
        pagination={false}
        columns={[
          { title: 'Mã', dataIndex: 'code', width: 140 },
          { title: 'Tên', dataIndex: 'name', ellipsis: true },
          { title: 'Ghi chú', dataIndex: 'note', ellipsis: true },
          {
            title: 'Trạng thái',
            dataIndex: 'active',
            width: 130,
            render: (a: boolean) => (a ? <StatusTag tone="success">Hoạt động</StatusTag> : <StatusTag tone="neutral">Vô hiệu hóa</StatusTag>),
          },
          ...(canEdit
            ? [
                {
                  title: '',
                  key: 'actions',
                  width: 130,
                  render: (_: unknown, b: Building) => (
                    <Space>
                      <Button size="small" onClick={() => open(b)}>Sửa</Button>
                      <Popconfirm title={`Xóa tòa ${b.code}?`} onConfirm={() => remove.mutate(b.id)}>
                        <Button size="small" danger>Xóa</Button>
                      </Popconfirm>
                    </Space>
                  ),
                },
              ]
            : []),
        ]}
      />
        )}
      </QueryState>
      <Modal
        title={editing?.id ? 'Sửa tòa nhà' : 'Thêm tòa nhà'}
        open={editing !== null}
        onCancel={() => setEditing(null)}
        onOk={() => form.submit()}
        confirmLoading={save.isPending}
        okText="Lưu"
        forceRender
      >
        <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
          <Form.Item name="code" label="Mã" rules={[{ required: true }, CODE_RULE]} normalize={(v: string) => v?.toUpperCase()}>
            <Input placeholder="DOM_A" />
          </Form.Item>
          <Form.Item name="name" label="Tên" rules={[{ required: true }]}>
            <Input placeholder="Tòa A" />
          </Form.Item>
          <Form.Item name="note" label="Ghi chú">
            <Input.TextArea rows={2} />
          </Form.Item>
          <Form.Item name="active" label="Hoạt động" valuePropName="checked" extra="Tòa vô hiệu hóa thì mọi phòng trong tòa không được tính sức chứa.">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </Space>
  )
}

export { CODE_RULE }
