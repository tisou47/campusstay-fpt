import { Button } from 'antd'
import type { TableProps } from 'antd'
import type { Condition, RoomAsset } from '../api/types'
import { ASSET_CONDITION } from '../lib/asset'
import { DataTable } from './ui/DataTable'
import { StatusTag } from './ui/StatusTag'

/** With `pagination`: the list spans rooms, so it names them. */
export function AssetTable({ data, onOpen, pagination = false }: {
  data: RoomAsset[]; onOpen: (a: RoomAsset) => void; pagination?: TableProps<RoomAsset>['pagination']
}) {
  return (
    <DataTable<RoomAsset>
      rowKey="id"
      dataSource={data}
      locale={{ emptyText: 'Không có món nào.' }}
      pagination={pagination}
      onRow={(a) => ({ onClick: () => onOpen(a), style: { cursor: 'pointer' } })}
      columns={[
        {
          title: 'Mã', dataIndex: 'code', width: 120,
          render: (code: string, a) => (
            <Button type="link" data-testid={`open-${a.id}`} style={{ padding: 0, height: 'auto' }}
              onClick={(e) => { e.stopPropagation(); onOpen(a) }}>{code}</Button>
          ),
        },
        { title: 'Món', dataIndex: 'itemName' },
        ...(pagination ? [{ title: 'Phòng', dataIndex: 'roomLabel', width: 140 }] : []),
        { title: 'Giường', dataIndex: 'bedLabel', width: 90, render: (b: string | null) => b ?? 'Chung' },
        {
          title: 'Tình trạng', dataIndex: 'condition', width: 110,
          render: (c: Condition) => <StatusTag tone={ASSET_CONDITION[c].tone}>{ASSET_CONDITION[c].label}</StatusTag>,
        },
        { title: 'Phiếu đang mở', dataIndex: 'openRequestCode', width: 140, render: (c: string | null) => c ?? '—' },
      ]}
    />
  )
}
