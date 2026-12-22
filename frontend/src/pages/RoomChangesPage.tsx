import { useQuery } from '@tanstack/react-query'
import { Button, Select, Space } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import type { PageResult, RoomChangeKind, RoomChangeRequest, RoomChangeStatus } from '../api/types'
import { RoomChangeDrawer } from '../components/RoomChangeDrawer'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { kindLabel, KINDS, statusLabel, STATUSES, statusTone } from '../lib/roomChange'
import { vnTime } from '../lib/tasks'
import { useCatalogs } from './RoomFormModal'

const SIZE = 20

/** Đơn đổi phòng students sent; the ones waiting for the manager first (spec 2026-12-22 doi-phong §5.4). */
export function RoomChangesPage() {
  const { buildings } = useCatalogs()
  const [buildingId, setBuildingId] = useState<number>()
  const [status, setStatus] = useState<RoomChangeStatus>()
  const [kind, setKind] = useState<RoomChangeKind>()
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState<number | null>(null)

  const params = new URLSearchParams({ page: String(page), size: String(SIZE) })
  if (buildingId) params.set('buildingId', String(buildingId))
  if (status) params.set('status', status)
  if (kind) params.set('kind', kind)
  const list = useQuery({
    queryKey: ['room-changes', 'list', params.toString()],
    queryFn: () => api<PageResult<RoomChangeRequest>>(`/admin/room-changes?${params}`),
  })
  const filter = <T,>(set: (v: T) => void) => (v: T) => {
    set(v)
    setPage(0)
  }

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Đổi phòng" />
      <Space wrap>
        <Select allowClear placeholder="Tòa" aria-label="Tòa" style={{ width: 140 }} value={buildingId} onChange={filter(setBuildingId)}
          options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
        <Select allowClear placeholder="Mọi trạng thái" aria-label="Trạng thái" style={{ width: 230 }} value={status} onChange={filter(setStatus)}
          options={STATUSES.map((s) => ({ value: s, label: statusLabel(s) }))} />
        <Select allowClear placeholder="Loại đơn" aria-label="Loại đơn" style={{ width: 160 }} value={kind} onChange={filter(setKind)}
          options={KINDS.map((k) => ({ value: k, label: kindLabel(k) }))} />
      </Space>
      <QueryState query={list} errorText="Không tải được danh sách đơn đổi phòng.">
        {(data) => (
          <DataTable<RoomChangeRequest>
            rowKey="id"
            dataSource={data.items}
            locale={{ emptyText: 'Không có đơn đổi phòng nào.' }}
            pagination={{ current: page + 1, pageSize: SIZE, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
            onRow={(r) => ({ onClick: () => setOpen(r.id), style: { cursor: 'pointer' } })}
            columns={[
              {
                title: 'Mã', dataIndex: 'code',
                render: (code: string, r) => (
                  <Button type="link" data-testid={`open-${r.id}`} style={{ padding: 0, height: 'auto' }}
                    onClick={(e) => { e.stopPropagation(); setOpen(r.id) }}>{code}</Button>
                ),
              },
              { title: 'Loại', dataIndex: 'kind', render: kindLabel },
              { title: 'Sinh viên', key: 'student', ellipsis: true, render: (_: unknown, r) => `${r.studentCode} — ${r.studentName}` },
              { title: 'Giường lúc gửi', dataIndex: 'bedLabel' },
              {
                title: 'Muốn chuyển đến', key: 'to', ellipsis: true,
                render: (_: unknown, r) => r.kind === 'SWAP' ? `${r.partnerCode} (${r.partnerBedLabel})` : r.wantedRoomTypeName ?? 'Phòng khác',
              },
              { title: 'Trạng thái', dataIndex: 'status', render: (s: string) => <StatusTag tone={statusTone(s)}>{statusLabel(s)}</StatusTag> },
              { title: 'Gửi lúc', dataIndex: 'createdAt', render: (d: string) => vnTime(d) },
            ]}
          />
        )}
      </QueryState>
      <RoomChangeDrawer id={open} onClose={() => setOpen(null)} />
    </Space>
  )
}
