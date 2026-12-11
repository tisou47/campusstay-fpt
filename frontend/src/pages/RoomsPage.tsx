import { useQuery } from '@tanstack/react-query'
import { Button, Card, InputNumber, Select, Space, Table, Tabs, Tag } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { BED_STATUS, GENDER_LABEL, ROOM_STATUS_LABEL, type PageResult, type Room } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { DoorCodeModal } from '../components/DoorCodeModal'
import { BulkRoomsModal } from './BulkRoomsModal'
import { FloorPlanView } from './FloorPlanView'
import { RoomFormModal, genderOptions, roomStatusOptions, useCatalogs } from './RoomFormModal'

interface Filters {
  buildingId?: number
  floor?: number
  roomTypeId?: number
  gender?: string
  status?: string
}

export function RoomsPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const canSetCode = useHasRole('DORM_STAFF', 'DORM_MANAGER')
  const [coding, setCoding] = useState<Room | null>(null)
  const { buildings, roomTypes } = useCatalogs()
  const [filters, setFilters] = useState<Filters>({})
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<Partial<Room> | null>(null)
  const [bulkOpen, setBulkOpen] = useState(false)
  const set = (patch: Filters) => {
    setFilters({ ...filters, ...patch })
    setPage(0)
  }

  const params = new URLSearchParams({ page: String(page), size: '50' })
  Object.entries(filters).forEach(([k, v]) => v != null && params.set(k, String(v)))
  const { data, isLoading } = useQuery({
    queryKey: ['rooms', params.toString()],
    queryFn: () => api<PageResult<Room>>(`/admin/rooms?${params}`),
  })

  const list = (
    <>
      <Space wrap style={{ marginBottom: 16 }}>
        <Select allowClear placeholder="Tòa" style={{ width: 160 }} onChange={(v) => set({ buildingId: v })}
          options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
        <InputNumber placeholder="Tầng" min={0} max={50} onChange={(v) => set({ floor: v ?? undefined })} />
        <Select allowClear placeholder="Loại phòng" style={{ width: 160 }} onChange={(v) => set({ roomTypeId: v })}
          options={roomTypes.map((t) => ({ value: t.id, label: t.code }))} />
        <Select allowClear placeholder="Giới tính" style={{ width: 120 }} onChange={(v) => set({ gender: v })} options={genderOptions} />
        <Select allowClear placeholder="Trạng thái" style={{ width: 160 }} onChange={(v) => set({ status: v })} options={roomStatusOptions} />
      </Space>
      <Table
        rowKey="id"
        loading={isLoading}
        dataSource={data?.items}
        pagination={{ current: page + 1, pageSize: 50, total: data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        columns={[
          { title: 'Phòng', dataIndex: 'displayName' },
          { title: 'Tầng', dataIndex: 'floor' },
          { title: 'Loại phòng', dataIndex: 'roomTypeCode' },
          { title: 'Giới tính', dataIndex: 'gender', render: (g: Room['gender']) => GENDER_LABEL[g] },
          { title: 'Trạng thái', dataIndex: 'status', render: (s: Room['status']) => <Tag color={s === 'ACTIVE' ? 'green' : undefined}>{ROOM_STATUS_LABEL[s]}</Tag> },
          {
            title: 'Giường',
            key: 'beds',
            render: (_: unknown, r: Room) => r.beds.map((b) => <Tag key={b.id} color={BED_STATUS[b.status].color}>{b.label}</Tag>),
          },
          {
            title: '',
            key: 'actions',
            render: (_: unknown, r: Room) => (
              <Space>
                {canEdit && <Button size="small" onClick={() => setEditing(r)}>Sửa</Button>}
                {canSetCode && <Button size="small" onClick={() => setCoding(r)}>Mã cửa</Button>}
              </Space>
            ),
          },
        ]}
      />
    </>
  )

  return (
    <Card
      title="Phòng"
      extra={
        canEdit && (
          <Space>
            <Button onClick={() => setEditing({})}>Thêm phòng</Button>
            <Button type="primary" onClick={() => setBulkOpen(true)}>Tạo hàng loạt</Button>
          </Space>
        )
      }
    >
      <Tabs
        items={[
          { key: 'list', label: 'Danh sách', children: list },
          { key: 'plan', label: 'Sơ đồ', children: <FloorPlanView /> },
        ]}
      />
      <RoomFormModal room={editing} onClose={() => setEditing(null)} />
      <BulkRoomsModal open={bulkOpen} onClose={() => setBulkOpen(false)} />
      <DoorCodeModal room={coding && { id: coding.id, label: coding.displayName }} onClose={() => setCoding(null)} />
    </Card>
  )
}
