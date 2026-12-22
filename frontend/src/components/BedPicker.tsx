import { Alert, Select, Space, Typography } from 'antd'
import type { TransferTarget } from '../api/types'
import { formatVnd } from '../lib/format'
import { diffText } from '../lib/roomChange'

/** A free bed to move a student to, and what the move costs them. */
export function BedPicker({ targets, loading, value, onChange }: {
  targets: TransferTarget[] | undefined
  loading: boolean
  value: number | null
  onChange: (bedSpaceId: number) => void
}) {
  const chosen = targets?.find((t) => t.bedSpaceId === value)
  const diff = Number(chosen?.diff)
  return (
    <Space orientation="vertical" style={{ width: '100%' }}>
      <Select aria-label="Giường mới" showSearch={{ optionFilterProp: 'label' }} style={{ width: '100%' }} loading={loading}
        placeholder="Chọn giường trống" value={value} onChange={onChange}
        options={(targets ?? []).map((t) => ({
          value: t.bedSpaceId,
          label: `${t.label} — ${t.roomTypeName} (${formatVnd(t.price)}/kỳ, đang có ${t.occupants} người)`,
        }))} />
      {chosen && (
        <Alert type={diff > 0 ? 'warning' : 'info'} showIcon title={<>
          Chênh lệch giá: <Typography.Text type={diff > 0 ? 'danger' : diff < 0 ? 'success' : undefined}>{diffText(diff)}</Typography.Text>
        </>} />
      )}
    </Space>
  )
}
