import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Button, InputNumber, Select, Space, Tabs } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { BED_STATUS, GENDER_LABEL, ROOM_STATUS_LABEL, type PageResult, type Room } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { DoorCodeModal } from '../components/DoorCodeModal'
import { RoomAssetsDrawer } from '../components/RoomAssetsDrawer'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag, type Tone } from '../components/ui/StatusTag'
import { BulkRoomsModal } from './BulkRoomsModal'
import { FloorPlanView } from './FloorPlanView'
import { RoomFormModal, genderOptions, roomStatusOptions, useCatalogs } from './RoomFormModal'

const BED_TONE: Record<keyof typeof BED_STATUS, Tone> = { ACTIVE: 'success', MAINTENANCE: 'warning', STAFF_ONLY: 'info' }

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
  const [listing, setListing] = useState<Room | null>(null)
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
  const rooms = useQuery({
    queryKey: ['rooms', params.toString()],
    queryFn: () => api<PageResult<Room>>(`/admin/rooms?${params}`),
    placeholderData: keepPreviousData, // paging or filtering keeps the table on screen while the next page loads
  })

  const list = (
    <>
      <Space wrap style={{ marginBottom: 16 }}>
        <Select allowClear aria-label="Tòa" placeholder="Tòa" style={{ width: 160 }} onChange={(v) => set({ buildingId: v })}
          options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
        <InputNumber aria-label="Tầng" placeholder="Tầng" min={0} max={50} onChange={(v) => set({ floor: v ?? undefined })} />
        <Select allowClear aria-label="Loại phòng" placeholder="Loại phòng" style={{ width: 160 }} onChange={(v) => set({ roomTypeId: v })}
          options={roomTypes.map((t) => ({ value: t.id, label: t.code }))} />
        <Select allowClear aria-label="Giới tính" placeholder="Giới tính" style={{ width: 120 }} onChange={(v) => set({ gender: v })} options={genderOptions} />
        <Select allowClear aria-label="Trạng thái" placeholder="Trạng thái" style={{ width: 160 }} onChange={(v) => set({ status: v })} options={roomStatusOptions} />
      </Space>
      <QueryState query={rooms} errorText="Không tải được danh sách phòng." isEmpty={(d) => d.items.length === 0} empty="Không có phòng nào khớp bộ lọc.">
        {(data) => (
      <DataTable<Room>
        rowKey="id"
        loading={rooms.isFetching}
        dataSource={data.items}
        pagination={{ current: page + 1, pageSize: 50, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        columns={[
          { title: 'Phòng', dataIndex: 'displayName', width: 120 },
          { title: 'Tầng', dataIndex: 'floor', width: 72 },
          { title: 'Loại phòng', dataIndex: 'roomTypeCode', width: 120, ellipsis: true },
          { title: 'Giới tính', dataIndex: 'gender', width: 96, render: (g: Room['gender']) => GENDER_LABEL[g] },
          {
            title: 'Trạng thái', dataIndex: 'status', width: 120,
            render: (s: Room['status']) => <StatusTag tone={s === 'ACTIVE' ? 'success' : 'neutral'}>{ROOM_STATUS_LABEL[s]}</StatusTag>,
          },
          {
            title: 'Giường',
            key: 'beds',
            render: (_: unknown, r: Room) => (
              <Space size={4} wrap>
                {r.beds.map((b) => (
                  <span key={b.id} title={`${b.label}: ${BED_STATUS[b.status].label}`}><StatusTag tone={BED_TONE[b.status]}>{b.label}</StatusTag></span>
                ))}
              </Space>
            ),
          },
          {
            title: '',
            key: 'actions',
            width: 230,
            render: (_: unknown, r: Room) => (
              <Space>
                {canEdit && <Button size="small" onClick={() => setEditing(r)}>Sửa</Button>}
                {canSetCode && <Button size="small" onClick={() => setListing(r)}>Tài sản</Button>}
                {canSetCode && <Button size="small" onClick={() => setCoding(r)}>Mã cửa</Button>}
              </Space>
            ),
          },
        ]}
      />
        )}
      </QueryState>
    </>
  )

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader
        title="Phòng"
        extra={
          canEdit && (
            <Space wrap>
              <Button onClick={() => setEditing({})}>Thêm phòng</Button>
              <Button type="primary" onClick={() => setBulkOpen(true)}>Tạo hàng loạt</Button>
            </Space>
          )
        }
      />
      <Tabs
        items={[
          { key: 'list', label: 'Danh sách', children: list },
          { key: 'plan', label: 'Sơ đồ', children: <FloorPlanView /> },
        ]}
      />
      <RoomFormModal room={editing} onClose={() => setEditing(null)} />
      <BulkRoomsModal open={bulkOpen} onClose={() => setBulkOpen(false)} />
      <RoomAssetsDrawer room={listing} onClose={() => setListing(null)} />
      <DoorCodeModal room={coding && { id: coding.id, label: coding.displayName }} onClose={() => setCoding(null)} />
    </Space>
  )
}
