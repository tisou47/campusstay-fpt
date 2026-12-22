import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Checkbox, Modal, Popconfirm, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type InspectionItem, type RoomType } from '../api/types'
import { groupItems } from '../lib/inspection'
import { useApiError } from '../lib/useApiError'
import { QueryState } from './ui/QueryState'

/** What a room of this type should have. Rooms already there change only through "Bổ sung vào phòng đang có". */
export function RoomTypeItemsModal({ type, onClose }: { type: RoomType | null; onClose: () => void }) {
  return type && <Items key={type.id} type={type} onClose={onClose} />
}

function Items({ type, onClose }: { type: RoomType; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const key = ['room-type-items', type.id]
  const catalog = useQuery({ queryKey: ['inspection-items'], queryFn: () => api<InspectionItem[]>('/admin/inspection-items') })
  const saved = useQuery({ queryKey: key, queryFn: () => api<number[]>(`/admin/room-types/${type.id}/items`) })
  const [edited, setEdited] = useState<number[] | null>(null)
  const value = edited ?? saved.data ?? []

  const save = useMutation({
    mutationFn: (itemIds: number[]) => api(`/admin/room-types/${type.id}/items`, json('PUT', { itemIds })),
    onSuccess: (_, itemIds) => {
      message.success('Đã lưu danh sách món')
      qc.setQueryData(key, itemIds)
      setEdited(null)
    },
    onError,
  })
  const apply = useMutation({
    mutationFn: () => api<{ added: number }>(`/admin/room-types/${type.id}/items/apply`, { method: 'POST' }),
    onSuccess: (r) => {
      message.success(r.added === 0 ? 'Mọi phòng đã đủ món' : `Đã thêm ${r.added} món`)
      qc.invalidateQueries({ queryKey: ['assets'] })
    },
    onError,
  })
  return (
    <Modal title={`Tài sản của loại phòng ${type.code}`} open onCancel={onClose} footer={(
      <Space wrap>
        <Button onClick={onClose}>Đóng</Button>
        {type.roomCount > 0 && (
          <Popconfirm title={`Thêm món còn thiếu vào ${type.roomCount} phòng?`} description="Không bỏ món nào đang có trong phòng."
            okText="Bổ sung" cancelText="Đóng" onConfirm={() => apply.mutate()}>
            <Button disabled={edited !== null} loading={apply.isPending}>Bổ sung vào phòng đang có</Button>
          </Popconfirm>
        )}
        <Button type="primary" disabled={edited === null} loading={save.isPending} onClick={() => save.mutate(value)}>Lưu</Button>
      </Space>
    )}>
      <Typography.Paragraph type="secondary">
        Phòng tạo mới có sẵn các món này. Lưu danh sách không đổi phòng đang có.
      </Typography.Paragraph>
      <QueryState query={catalog} errorText="Không tải được danh mục tài sản.">
        {(items) => (
          <QueryState query={saved} errorText="Không tải được món của loại phòng.">
            {() => (
              <Checkbox.Group value={value} style={{ display: 'block' }}
                onChange={(shown) => setEdited([...value.filter((id) => !items.some((i) => i.active && i.id === id)), ...shown])}>
                {groupItems(items.filter((i) => i.active)).map((g) => (
                  <div key={g.category} style={{ marginBottom: 12 }}>
                    <Typography.Text strong>{g.category}</Typography.Text>
                    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px 16px', marginTop: 4 }}>
                      {g.items.map((i) => <Checkbox key={i.id} value={i.id}>{i.name}</Checkbox>)}
                    </div>
                  </div>
                ))}
              </Checkbox.Group>
            )}
          </QueryState>
        )}
      </QueryState>
    </Modal>
  )
}
