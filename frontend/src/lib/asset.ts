import type { AssetEvent, Condition } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'

export const ASSET_CONDITION: Record<Condition, { label: string; tone: Tone }> = {
  OK: { label: 'Tốt', tone: 'success' },
  DAMAGED: { label: 'Hỏng', tone: 'warning' },
  MISSING: { label: 'Mất', tone: 'error' },
}

export const assetConditionOptions = (Object.keys(ASSET_CONDITION) as Condition[])
  .map((value) => ({ value, label: ASSET_CONDITION[value].label }))

export const ASSET_SOURCE: Record<AssetEvent['source'], string> = {
  MANUAL: 'Nhập tay', INSPECTION: 'Biên bản', MAINTENANCE: 'Phiếu sửa chữa', CHECK: 'Kiểm tra định kỳ',
}

export function assetEventText(e: AssetEvent) {
  if (e.kind === 'ADDED') return 'Thêm vào phòng'
  if (e.kind === 'REMOVED') return 'Bỏ khỏi phòng'
  return `${ASSET_CONDITION[e.fromCondition!].label} → ${ASSET_CONDITION[e.toCondition!].label}`
}
