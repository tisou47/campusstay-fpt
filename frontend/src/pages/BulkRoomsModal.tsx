import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Form, Input, InputNumber, Modal, Select, Space } from 'antd'
import { api } from '../api/client'
import { json } from '../api/types'
import { useApiError } from '../lib/useApiError'
import { genderOptions, useCatalogs } from './RoomFormModal'

export function BulkRoomsModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const { buildings, roomTypes } = useCatalogs()
  const prefix: string = Form.useWatch('prefix', form) ?? ''
  const from: number | undefined = Form.useWatch('from', form)
  const to: number | undefined = Form.useWatch('to', form)

  const save = useMutation({
    mutationFn: (v: object) => api<{ created: number }>('/admin/rooms/bulk', json('POST', v)),
    onSuccess: (r) => {
      message.success(`Đã tạo ${r.created} phòng`)
      qc.invalidateQueries({ queryKey: ['rooms'] })
      qc.invalidateQueries({ queryKey: ['floor-plan'] })
      qc.invalidateQueries({ queryKey: ['room-types'] })
      onClose()
    },
    onError,
  })

  return (
    <Modal title="Tạo phòng hàng loạt" open={open} onCancel={onClose} onOk={() => form.submit()} confirmLoading={save.isPending} okText="Tạo" forceRender>
      <Form form={form} layout="vertical" initialValues={{ floor: 1, gender: 'MALE' }} onFinish={(v) => save.mutate(v)}>
        <Form.Item name="buildingId" label="Tòa" rules={[{ required: true }]}>
          <Select options={buildings.map((b) => ({ value: b.id, label: `${b.code} — ${b.name}` }))} />
        </Form.Item>
        <Form.Item name="roomTypeId" label="Loại phòng" rules={[{ required: true }]}>
          <Select options={roomTypes.map((t) => ({ value: t.id, label: `${t.code} — ${t.name} (${t.capacity} giường)` }))} />
        </Form.Item>
        <Space wrap>
          <Form.Item name="floor" label="Tầng" rules={[{ required: true }]}>
            <InputNumber min={0} max={50} />
          </Form.Item>
          <Form.Item name="from" label="Từ số" rules={[{ required: true }]}>
            <InputNumber min={0} placeholder="101" />
          </Form.Item>
          <Form.Item name="to" label="Đến số" rules={[{ required: true }]}>
            <InputNumber min={0} placeholder="120" />
          </Form.Item>
          <Form.Item name="prefix" label="Tiền tố (tùy chọn)">
            <Input maxLength={10} style={{ width: 120 }} />
          </Form.Item>
        </Space>
        <Form.Item name="gender" label="Giới tính" rules={[{ required: true }]}>
          <Select options={genderOptions} />
        </Form.Item>
        {from != null && to != null && (
          <div>
            Sẽ tạo {Math.max(to - from + 1, 0)} phòng: {prefix}{from} … {prefix}{to} (tối đa 200 phòng; trùng số nào thì không tạo phòng nào).
          </div>
        )}
      </Form>
    </Modal>
  )
}
