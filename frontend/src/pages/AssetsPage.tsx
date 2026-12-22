import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Select, Space } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import type { Building, Condition, InspectionItem, PageResult, RoomAsset } from '../api/types'
import { AssetDrawer } from '../components/AssetDrawer'
import { AssetTable } from '../components/AssetTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { assetConditionOptions } from '../lib/asset'

const SIZE = 20

interface Filters {
  buildingId?: number
  itemId?: number
  condition?: Condition
}

/** Every room's things in one list (spec 2026-12-22 tai-san-phong §5.4); adding happens in the room, on the Phòng page. */
export function AssetsPage() {
  const [filters, setFilters] = useState<Filters>({})
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState<RoomAsset | null>(null)
  const buildings = useQuery({ queryKey: ['buildings'], queryFn: () => api<Building[]>('/admin/buildings') })
  const items = useQuery({ queryKey: ['inspection-items'], queryFn: () => api<InspectionItem[]>('/admin/inspection-items') })
  const set = (patch: Filters) => {
    setFilters({ ...filters, ...patch })
    setPage(0)
  }
  const params = new URLSearchParams({ page: String(page), size: String(SIZE) })
  Object.entries(filters).forEach(([k, v]) => v != null && params.set(k, String(v)))
  const list = useQuery({
    queryKey: ['assets', params.toString()],
    queryFn: () => api<PageResult<RoomAsset>>(`/admin/assets?${params}`),
    placeholderData: keepPreviousData,
  })
  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Tài sản phòng" />
      <Space wrap>
        <Select allowClear aria-label="Tòa" placeholder="Mọi tòa" style={{ width: 160 }} onChange={(v) => set({ buildingId: v })}
          options={(buildings.data ?? []).map((b) => ({ value: b.id, label: b.code }))} />
        <Select allowClear aria-label="Món" placeholder="Mọi món" style={{ width: 200 }} showSearch={{ optionFilterProp: 'label' }}
          onChange={(v) => set({ itemId: v })} options={(items.data ?? []).filter((i) => i.active).map((i) => ({ value: i.id, label: i.name }))} />
        <Select allowClear aria-label="Tình trạng" placeholder="Mọi tình trạng" style={{ width: 160 }} onChange={(v) => set({ condition: v })}
          options={assetConditionOptions} />
      </Space>
      <QueryState query={list} errorText="Không tải được danh sách tài sản.">
        {(data) => (
          <AssetTable data={data.items} onOpen={setOpen}
            pagination={{ current: page + 1, pageSize: SIZE, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }} />
        )}
      </QueryState>
      <AssetDrawer asset={open} onChange={setOpen} />
    </Space>
  )
}
