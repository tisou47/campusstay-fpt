import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Form, Input, InputNumber, Modal, Popconfirm, Button, Select } from 'antd'
import { useEffect } from 'react'
import { api } from '../api/client'
import { GENDER_LABEL, ROOM_STATUS_LABEL, json, type Building, type Room, type RoomType } from '../api/types'
import { useApiError } from '../lib/useApiError'

export const genderOptions = Object.entries(GENDER_LABEL).map(([value, label]) => ({ value, label }))
export const roomStatusOptions = Object.entries(ROOM_STATUS_LABEL).map(([value, label]) => ({ value, label }))

export function useCatalogs() {
  const buildings = useQuery({ queryKey: ['buildings'], queryFn: () => api<Building[]>('/admin/buildings') })
  const roomTypes = useQuery({ queryKey: ['room-types'], queryFn: () => api<RoomType[]>('/admin/room-types') })
  return { buildings: buildings.data ?? [], roomTypes: roomTypes.data ?? [] }
}

/** Create (room = {}) or edit a room. Changing the room type adds or removes beds to match its capacity. */
export function RoomFormModal({ room, onClose }: { room: Partial<Room> | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { buildings, roomTypes } = useCatalogs()

  useEffect(() => {
    if (!room) return
    form.resetFields() // dòng 3: the last room's number and note must not carry into "Thêm phòng"
    form.setFieldsValue({ floor: 1, gender: 'MALE', status: 'ACTIVE', note: '', ...room })
  }, [room, form])

  const done = () => {
    qc.invalidateQueries({ queryKey: ['rooms'] })
    qc.invalidateQueries({ queryKey: ['floor-plan'] })
    qc.invalidateQueries({ queryKey: ['room-types'] })
    onClose()
  }
  const save = useMutation({
    mutationFn: (v: Partial<Room>) =>
      room?.id ? api(`/admin/rooms/${room.id}`, json('PUT', v)) : api('/admin/rooms', json('POST', v)),
    onSuccess: done,
    onError,
  })
  const remove = useMutation({
    mutationFn: () => api(`/admin/rooms/${room?.id}`, { method: 'DELETE' }),
    onSuccess: done,
    onError,
  })

  return (
    <Modal
      title={room?.id ? `Sửa phòng ${room.displayName}` : 'Thêm phòng'}
      open={room !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      confirmLoading={save.isPending}
      okText="Lưu"
      forceRender
      footer={(origin) => (
        <>
          {room?.id && (
            <Popconfirm title="Xóa phòng này cùng các giường?" onConfirm={() => remove.mutate()}>
              <Button danger style={{ float: 'left' }}>Xóa phòng</Button>
            </Popconfirm>
          )}
          {origin}
        </>
      )}
    >
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        {!room?.id && (
          <Form.Item name="buildingId" label="Tòa" rules={[{ required: true }]}>
            <Select options={buildings.map((b) => ({ value: b.id, label: `${b.code} — ${b.name}` }))} />
          </Form.Item>
        )}
        <Form.Item name="roomTypeId" label="Loại phòng" rules={[{ required: true }]} extra="Số giường luôn bằng sức chứa của loại phòng.">
          <Select options={roomTypes.map((t) => ({ value: t.id, label: `${t.code} — ${t.name} (${t.capacity} giường)` }))} />
        </Form.Item>
        <Form.Item name="floor" label="Tầng" rules={[{ required: true }]}>
          <InputNumber min={0} max={50} />
        </Form.Item>
        <Form.Item name="roomNumber" label="Số phòng" rules={[{ required: true }, { pattern: /^[A-Za-z0-9_-]{1,20}$/, message: 'Chỉ gồm chữ, số, _ và -' }]}>
          <Input placeholder="101" />
        </Form.Item>
        <Form.Item name="gender" label="Giới tính" rules={[{ required: true }]}>
          <Select options={genderOptions} />
        </Form.Item>
        <Form.Item name="status" label="Trạng thái" rules={[{ required: true }]}>
          <Select options={roomStatusOptions} />
        </Form.Item>
        <Form.Item name="note" label="Ghi chú">
          <Input.TextArea rows={2} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
