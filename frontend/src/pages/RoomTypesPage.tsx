import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button, Form, Input, InputNumber, Modal, Popconfirm, Space, Switch } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type RoomType } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { RoomTypeItemsModal } from '../components/RoomTypeItemsModal'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { useApiError } from '../lib/useApiError'
import { CODE_RULE } from './BuildingsPage'

export function RoomTypesPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const qc = useQueryClient()
  const onError = useApiError()
  const [editing, setEditing] = useState<Partial<RoomType> | null>(null)
  const [items, setItems] = useState<RoomType | null>(null)
  const [form] = Form.useForm()
  const types = useQuery({ queryKey: ['room-types'], queryFn: () => api<RoomType[]>('/admin/room-types') })

  const save = useMutation({
    mutationFn: (values: Partial<RoomType>) =>
      editing?.id
        ? api<RoomType>(`/admin/room-types/${editing.id}`, json('PUT', { ...values, capacity: values.capacity ?? editing.capacity }))
        : api<RoomType>('/admin/room-types', json('POST', values)),
    onSuccess: (saved) => {
      if (!editing?.id) setItems(saved) // it starts with the whole catalog: take out what it lacks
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
      elecQuotaKwhPerRoomTerm: 200, waterQuotaM3PerRoomTerm: 12, active: true, ...t,
    })
  }

  const capacityLocked = (editing?.roomCount ?? 0) > 0

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Loại phòng" extra={canEdit && <Button type="primary" onClick={() => open({})}>Thêm loại phòng</Button>} />
      <QueryState query={types} errorText="Không tải được danh sách loại phòng." isEmpty={(d) => d.length === 0} empty="Chưa có loại phòng nào. Bấm Thêm loại phòng để bắt đầu.">
        {(data) => (
      <DataTable<RoomType>
        rowKey="id"
        dataSource={data}
        pagination={false}
        columns={[
          { title: 'Mã', dataIndex: 'code', width: 110 },
          { title: 'Tên (sinh viên thấy)', dataIndex: 'name', ellipsis: true },
          { title: 'Sức chứa', dataIndex: 'capacity', width: 90 },
          { title: 'Điều hòa', dataIndex: 'hasAirConditioner', width: 90, render: (v: boolean) => (v ? 'Có' : 'Không') },
          // Quotas are per room per term; the unit sits in the cell so the heading stays one short line at 1366px.
          { title: 'Định mức điện', dataIndex: 'elecQuotaKwhPerRoomTerm', width: 130, render: (v: number) => `${v} kWh/kỳ` },
          { title: 'Định mức nước', dataIndex: 'waterQuotaM3PerRoomTerm', width: 130, render: (v: number) => `${v} m³/kỳ` },
          { title: 'Số phòng', dataIndex: 'roomCount', width: 90 },
          { title: 'Trạng thái', dataIndex: 'active', width: 130, render: (a: boolean) => (a ? <StatusTag tone="success">Hoạt động</StatusTag> : <StatusTag tone="neutral">Vô hiệu hóa</StatusTag>) },
          ...(canEdit
            ? [
                {
                  title: '',
                  key: 'actions',
                  width: 210,
                  render: (_: unknown, t: RoomType) => (
                    <Space>
                      <Button size="small" onClick={() => open(t)}>Sửa</Button>
                      <Button size="small" onClick={() => setItems(t)}>Tài sản</Button>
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
        )}
      </QueryState>
      <RoomTypeItemsModal type={items} onClose={() => setItems(null)} />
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
          <Space wrap>
            <Form.Item name="elecQuotaKwhPerRoomTerm" label="Định mức điện (kWh/phòng/kỳ)" rules={[{ required: true }]}>
              <InputNumber min={0} step={0.5} />
            </Form.Item>
            <Form.Item name="waterQuotaM3PerRoomTerm" label="Định mức nước (m³/phòng/kỳ)" rules={[{ required: true }]}>
              <InputNumber min={0} step={0.5} />
            </Form.Item>
          </Space>
          <Form.Item name="active" label="Hoạt động" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </Space>
  )
}
