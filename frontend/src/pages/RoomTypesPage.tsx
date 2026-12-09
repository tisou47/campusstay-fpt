import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button, Card, Form, Input, InputNumber, Modal, Popconfirm, Space, Switch, Table, Tag } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type RoomType } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { useApiError } from '../lib/useApiError'
import { CODE_RULE } from './BuildingsPage'

export function RoomTypesPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const qc = useQueryClient()
  const onError = useApiError()
  const [editing, setEditing] = useState<Partial<RoomType> | null>(null)
  const [form] = Form.useForm()
  const { data, isLoading } = useQuery({ queryKey: ['room-types'], queryFn: () => api<RoomType[]>('/admin/room-types') })

  const save = useMutation({
    mutationFn: (values: Partial<RoomType>) =>
      editing?.id
        ? api(`/admin/room-types/${editing.id}`, json('PUT', { ...values, capacity: values.capacity ?? editing.capacity }))
        : api('/admin/room-types', json('POST', values)),
    onSuccess: () => {
      setEditing(null)
      qc.invalidateQueries({ queryKey: ['room-types'] })
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: (id: number) => api(`/admin/room-types/${id}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['room-types'] }),
    onError,
  })

  function open(t: Partial<RoomType>) {
    setEditing(t)
    form.setFieldsValue({
      code: '', name: '', capacity: 4, hasAirConditioner: false, description: '',
      elecQuotaKwhPerBedMonth: 0, waterQuotaM3PerBedMonth: 0, active: true, ...t,
    })
  }

  const capacityLocked = (editing?.roomCount ?? 0) > 0

  return (
    <Card title="Loại phòng" extra={canEdit && <Button type="primary" onClick={() => open({})}>Thêm loại phòng</Button>}>
      <Table
        rowKey="id"
        loading={isLoading}
        dataSource={data}
        pagination={false}
        columns={[
          { title: 'Mã', dataIndex: 'code' },
          { title: 'Tên (sinh viên thấy)', dataIndex: 'name' },
          { title: 'Sức chứa', dataIndex: 'capacity' },
          { title: 'Điều hòa', dataIndex: 'hasAirConditioner', render: (v: boolean) => (v ? 'Có' : 'Không') },
          { title: 'Định mức điện (kWh/giường/tháng)', dataIndex: 'elecQuotaKwhPerBedMonth' },
          { title: 'Định mức nước (m³/giường/tháng)', dataIndex: 'waterQuotaM3PerBedMonth' },
          { title: 'Số phòng', dataIndex: 'roomCount' },
          { title: 'Trạng thái', dataIndex: 'active', render: (a: boolean) => (a ? <Tag color="green">Hoạt động</Tag> : <Tag>Vô hiệu hóa</Tag>) },
          ...(canEdit
            ? [
                {
                  title: '',
                  key: 'actions',
                  render: (_: unknown, t: RoomType) => (
                    <Space>
                      <Button size="small" onClick={() => open(t)}>Sửa</Button>
                      <Popconfirm title={`Xóa loại phòng ${t.code}?`} onConfirm={() => remove.mutate(t.id)}>
                        <Button size="small" danger>Xóa</Button>
                      </Popconfirm>
                    </Space>
                  ),
                },
              ]
            : []),
        ]}
      />
      <Modal
        title={editing?.id ? 'Sửa loại phòng' : 'Thêm loại phòng'}
        open={editing !== null}
        onCancel={() => setEditing(null)}
        onOk={() => form.submit()}
        confirmLoading={save.isPending}
        okText="Lưu"
        forceRender
      >
        <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
          <Form.Item name="code" label="Mã" rules={[{ required: true }, CODE_RULE]} normalize={(v: string) => v?.toUpperCase()}>
            <Input placeholder="R4_AC" />
          </Form.Item>
          <Form.Item name="name" label="Tên hiển thị cho sinh viên" rules={[{ required: true }]}>
            <Input placeholder="Phòng 4 người có điều hòa" />
          </Form.Item>
          <Form.Item
            name="capacity"
            label="Sức chứa (số giường)"
            rules={[{ required: true }]}
            extra={capacityLocked ? `Đã có ${editing?.roomCount} phòng dùng loại này nên không đổi được sức chứa.` : undefined}
          >
            <InputNumber min={1} max={20} disabled={capacityLocked} />
          </Form.Item>
          <Form.Item name="hasAirConditioner" label="Có điều hòa" valuePropName="checked">
            <Switch />
          </Form.Item>
          <Form.Item name="description" label="Mô tả cho sinh viên">
            <Input.TextArea rows={2} />
          </Form.Item>
          <Space>
            <Form.Item name="elecQuotaKwhPerBedMonth" label="Định mức điện (kWh/giường/tháng)" rules={[{ required: true }]}>
              <InputNumber min={0} step={0.5} />
            </Form.Item>
            <Form.Item name="waterQuotaM3PerBedMonth" label="Định mức nước (m³/giường/tháng)" rules={[{ required: true }]}>
              <InputNumber min={0} step={0.5} />
            </Form.Item>
          </Space>
          <Form.Item name="active" label="Hoạt động" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  )
}
