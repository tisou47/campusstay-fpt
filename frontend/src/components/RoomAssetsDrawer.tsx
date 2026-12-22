import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Drawer, Form, Modal, Select } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type InspectionItem, type Room, type RoomAsset } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { useApiError } from '../lib/useApiError'
import { AssetDrawer } from './AssetDrawer'
import { AssetTable } from './AssetTable'
import { QueryState } from './ui/QueryState'

/** Everything in one room; the manager adds what is missing here. */
export function RoomAssetsDrawer({ room, onClose }: { room: Room | null; onClose: () => void }) {
  const canEdit = useHasRole('DORM_MANAGER')
  const [open, setOpen] = useState<RoomAsset | null>(null)
  const [adding, setAdding] = useState(false)
  const list = useQuery({
    queryKey: ['assets', 'room', room?.id],
    queryFn: () => api<RoomAsset[]>(`/admin/rooms/${room!.id}/assets`),
    enabled: room !== null,
  })
  return (
    <Drawer open={room !== null} onClose={onClose} size="large" destroyOnHidden title={room && `Tài sản phòng ${room.displayName}`}
      extra={canEdit && <Button type="primary" onClick={() => setAdding(true)}>Thêm món</Button>}>
      <QueryState query={list} errorText="Không tải được tài sản của phòng.">
        {(data) => <AssetTable data={data} onOpen={setOpen} />}
      </QueryState>
      <AssetDrawer asset={open} onChange={setOpen} />
      {room && <AddModal key={room.id} room={room} open={adding} onClose={() => setAdding(false)} />}
    </Drawer>
  )
}

function AddModal({ room, open, onClose }: { room: Room; open: boolean; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [form] = Form.useForm<{ itemId: number; bedSpaceId?: number }>()
  const items = useQuery({ queryKey: ['inspection-items'], queryFn: () => api<InspectionItem[]>('/admin/inspection-items'), enabled: open })
  const active = (items.data ?? []).filter((i) => i.active)
  const itemId = Form.useWatch('itemId', form)
  const picked = active.find((i) => i.id === itemId)
  const add = useMutation({
    mutationFn: (v: { itemId: number; bedSpaceId?: number }) => api<RoomAsset>(`/admin/rooms/${room.id}/assets`, json('POST', v)),
    onSuccess: () => {
      message.success('Đã thêm món vào phòng')
      onClose()
    },
    onError,
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ['assets'] })
      qc.invalidateQueries({ queryKey: ['inspection-items'] })
    },
  })
  return (
    <Modal title={`Thêm món vào phòng ${room.displayName}`} open={open} okText="Thêm" cancelText="Đóng" confirmLoading={add.isPending}
      onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      <Form form={form} layout="vertical" preserve={false} onFinish={(v) => add.mutate(v)}>
        <Form.Item name="itemId" label="Món" rules={[{ required: true, message: 'Chọn món' }]}>
          <Select aria-label="Món" showSearch={{ optionFilterProp: 'label' }} loading={items.isLoading} options={active.map((i) => ({ value: i.id, label: i.name }))} />
        </Form.Item>
        {picked?.scope === 'PERSONAL' && (
          <Form.Item name="bedSpaceId" label="Giường" rules={[{ required: true, message: 'Chọn giường' }]}>
            <Select aria-label="Giường" options={room.beds.map((b) => ({ value: b.id, label: b.label }))} />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}
