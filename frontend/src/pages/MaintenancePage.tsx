import { useQuery } from '@tanstack/react-query'
import { Button, Checkbox, Select, Space, Tag } from 'antd'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import type { MaintenanceCategory, MaintenanceRequest, MaintenanceStatus, MaintenanceUrgency, PageResult } from '../api/types'
import { MaintenanceDrawer } from '../components/MaintenanceDrawer'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { CATEGORIES, categoryLabel, reporterText, STATUSES, statusLabel, statusTone, URGENCIES, urgencyLabel } from '../lib/maintenance'
import { useBuildingFilter } from '../lib/staffing'
import { vnTime } from '../lib/tasks'

const SIZE = 20

/** Phiếu sửa chữa students reported; urgent first, then the oldest (spec 2026-12-22 §4). */
export function MaintenancePage() {
  const [search, setSearch] = useSearchParams()
  // "Phiếu của tôi", from the dashboard: not narrowed to my buildings too, so the count there matches this list.
  const mine = search.get('mine') === 'true'
  const building = useBuildingFilter(!mine)
  const [status, setStatus] = useState<MaintenanceStatus>()
  const [category, setCategory] = useState<MaintenanceCategory>()
  const [urgency, setUrgency] = useState<MaintenanceUrgency>()
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState<number | null>(null)

  const params = new URLSearchParams({ page: String(page), size: String(SIZE) })
  building.apply(params)
  if (mine) params.set('mine', 'true')
  if (status) params.set('status', status)
  if (category) params.set('category', category)
  if (urgency) params.set('urgency', urgency)
  const list = useQuery({
    queryKey: ['maintenance', 'list', params.toString()],
    queryFn: () => api<PageResult<MaintenanceRequest>>(`/admin/maintenance-requests?${params}`),
    enabled: building.ready,
  })
  const filter = <T,>(set: (v: T) => void) => (v: T) => {
    set(v)
    setPage(0)
  }

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Sửa chữa" />
      <Space wrap>
        <Select allowClear placeholder="Tòa" aria-label="Tòa" style={{ width: 150 }} value={building.value} onChange={filter(building.onChange)}
          options={building.options} />
        <Select allowClear placeholder={mine ? 'Chưa sửa xong' : 'Chưa đóng'} aria-label="Trạng thái" style={{ width: 160 }} value={status} onChange={filter(setStatus)}
          options={STATUSES.map((s) => ({ value: s, label: statusLabel(s) }))} />
        <Select allowClear placeholder="Loại" aria-label="Loại" style={{ width: 160 }} value={category} onChange={filter(setCategory)}
          options={CATEGORIES.map((c) => ({ value: c, label: categoryLabel(c) }))} />
        <Select allowClear placeholder="Mức" aria-label="Mức" style={{ width: 120 }} value={urgency} onChange={filter(setUrgency)}
          options={URGENCIES.map((u) => ({ value: u, label: urgencyLabel(u) }))} />
        <Checkbox aria-label="Phiếu của tôi" checked={mine} onChange={(e) => { setSearch(e.target.checked ? { mine: 'true' } : {}); setPage(0) }}>
          Phiếu của tôi
        </Checkbox>
      </Space>
      <QueryState query={list} errorText="Không tải được danh sách phiếu sửa chữa.">
        {(data) => (
          <DataTable<MaintenanceRequest>
            rowKey="id"
            dataSource={data.items}
            locale={{ emptyText: status ? 'Không có phiếu nào.' : mine ? 'Bạn không còn phiếu nào chưa sửa xong.' : 'Không còn phiếu nào chưa đóng.' }}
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
              { title: 'Phòng', dataIndex: 'roomLabel' },
              {
                title: 'Loại', dataIndex: 'category',
                render: (c: string, r) => <>{categoryLabel(c)} {r.urgency === 'URGENT' && <Tag color="red">Khẩn</Tag>}</>,
              },
              { title: 'Trạng thái', dataIndex: 'status', render: (s: string) => <StatusTag tone={statusTone(s)}>{statusLabel(s)}</StatusTag> },
              { title: 'Người báo', key: 'reporter', ellipsis: true, render: (_: unknown, r) => reporterText(r) },
              { title: 'Người giữ', dataIndex: 'assigneeEmail', ellipsis: true, render: (e: string | null) => e ?? '—' },
              { title: 'Báo lúc', dataIndex: 'createdAt', render: (d: string) => vnTime(d) },
            ]}
          />
        )}
      </QueryState>
      <MaintenanceDrawer id={open} onClose={() => setOpen(null)} />
    </Space>
  )
}
