import { useQuery } from '@tanstack/react-query'
import { Button, Input, Radio, Space, Table, Tag, Typography, Upload } from 'antd'
import type { UploadFile, UploadProps } from 'antd'
import { useEffect } from 'react'
import { api } from '../api/client'
import { CONDITION, type Condition, type RecordItem, type RecordLine } from '../api/types'
import { ASSET_CONDITION } from '../lib/asset'
import { changedSince, groupItems } from '../lib/inspection'
import { formatVnd } from '../lib/format'
import { StatusTag } from './ui/StatusTag'

export interface InspectionValue {
  conditions: Partial<Record<string, Condition>>
  notes: Record<string, string>
  photos: UploadFile[]
  /** Staff photos per item code (lát 26 dòng 67); only RoomCheckDrawer uses them. */
  itemPhotos?: Record<string, UploadFile[]>
}

export const emptyInspection: InspectionValue = { conditions: {}, notes: {}, photos: [] }

/** Body of a record for the API; photos that failed or are still uploading are left out. */
export function recordBody(v: InspectionValue) {
  return {
    items: Object.entries(v.conditions).map(([code, condition]) => ({ code, condition, note: v.notes[code] || undefined })),
    photoIds: v.photos.filter((p) => p.status === 'done').map((p) => (p.response as { id: string }).id),
  }
}

const doneIds = (files: UploadFile[]) => files.filter((p) => p.status === 'done').map((p) => (p.response as { id: string }).id)

/** Photos of each item not marked OK, for the clerk's review. */
export function itemPhotoIds(v: InspectionValue): Record<string, string[]> {
  return Object.fromEntries(Object.entries(v.itemPhotos ?? {})
    .filter(([code]) => v.conditions[code] && v.conditions[code] !== 'OK')
    .map(([code, files]) => [code, doneIds(files)]))
}

/** Shared with the room check. */
export const uploadPhoto: UploadProps['customRequest'] = ({ file, onSuccess, onError }) => {
  const body = new FormData()
  body.append('file', file)
  api<{ id: string }>('/admin/files', { method: 'POST', body }).then((r) => onSuccess?.(r)).catch((e) => onError?.(e))
}

/**
 * One row per thing of the booking's bed and room (of `bedSpaceId` when moving there) with OK / Hỏng / Mất, and up to 10 photos (JPEG/PNG/WebP, ≤ 5 MB). With a
 * {@code baseline} (the check-in record) the items that went from OK to damaged or missing are highlighted.
 */
export function InspectionForm({ bookingId, bedSpaceId, value, onChange, baseline, itemPhotos }: {
  bookingId: number
  bedSpaceId?: number
  value: InspectionValue
  onChange: (v: InspectionValue) => void
  baseline?: RecordItem[]
  /** Show a photo upload on each item not marked OK. */
  itemPhotos?: boolean
}) {
  const { data: items, isLoading } = useQuery({
    queryKey: ['inspection-items', bookingId, bedSpaceId],
    queryFn: () => api<RecordLine[]>(`/admin/bookings/${bookingId}/inspection-items${bedSpaceId ? `?bedSpaceId=${bedSpaceId}` : ''}`),
  })
  const active = items ?? []
  // A thing taken out of the room since the student's record, or while this was open, is no longer asked about.
  const gone = items && Object.keys(value.conditions).some((code) => !items.some((i) => i.code === code))
  useEffect(() => {
    if (gone) onChange({ ...value, conditions: Object.fromEntries(Object.entries(value.conditions).filter(([code]) => items.some((i) => i.code === code))) })
  })
  const changed = baseline ? changedSince(baseline, value.conditions) : new Set<string>()
  const before = new Map((baseline ?? []).map((i) => [i.code, i.condition]))
  // Slice 13 spec 8.2: one block per category, each with its own "all OK".
  const setAll = (codes: string[]) =>
    onChange({ ...value, conditions: { ...value.conditions, ...Object.fromEntries(codes.map((c) => [c, 'OK' as Condition])) } })

  return (
    <>
      <Typography.Paragraph>
        Đánh dấu tình trạng từng mục. <a onClick={() => setAll(active.map((i) => i.code))}>Tất cả Tốt</a>
      </Typography.Paragraph>
      {isLoading && <Table loading dataSource={[]} size="small" pagination={false} />}
      {groupItems(active).map((g) => (
      <div key={g.category} style={{ marginBottom: 12 }}>
      <Space style={{ marginBottom: 4 }}>
        <Typography.Text strong>{g.category}</Typography.Text>
        <Button size="small" type="link" onClick={() => setAll(g.items.map((i) => i.code))}>Tất cả Tốt</Button>
      </Space>
      <Table
        rowKey="code"
        size="small"
        pagination={false}
        dataSource={g.items}
        rowClassName={(i) => (changed.has(i.code) ? 'inspection-changed' : '')}
        columns={[
          {
            title: 'Mục',
            dataIndex: 'name',
            render: (n: string, i) => (
              <Space size={4} wrap>
                {changed.has(i.code) ? <Typography.Text strong type="danger">{n}</Typography.Text> : n}
                {i.condition !== 'OK' && <StatusTag tone={ASSET_CONDITION[i.condition].tone}>Sổ: {ASSET_CONDITION[i.condition].label}</StatusTag>}
              </Space>
            ),
          },
          ...(baseline
            ? [{
                title: 'Lúc nhận phòng',
                key: 'before',
                render: (_: unknown, i: RecordLine) => {
                  const c = before.get(i.code)
                  return c ? <Tag color={CONDITION[c].color}>{CONDITION[c].label}</Tag> : '—'
                },
              }]
            : []),
          {
            title: 'Tình trạng',
            key: 'condition',
            render: (_: unknown, i: RecordLine) => (
              <Radio.Group
                size="small"
                optionType="button"
                value={value.conditions[i.code]}
                options={(Object.keys(CONDITION) as Condition[]).map((c) => ({ value: c, label: CONDITION[c].label }))}
                onChange={(e) => onChange({ ...value, conditions: { ...value.conditions, [i.code]: e.target.value } })}
              />
            ),
          },
          { title: 'Giá bồi thường', dataIndex: 'damagePrice', align: 'right', render: formatVnd },
          {
            title: 'Ghi chú',
            key: 'note',
            render: (_: unknown, i: RecordLine) => (
              <Input
                size="small"
                maxLength={500}
                value={value.notes[i.code]}
                onChange={(e) => onChange({ ...value, notes: { ...value.notes, [i.code]: e.target.value } })}
              />
            ),
          },
          ...(itemPhotos
            ? [{
                title: 'Ảnh món',
                key: 'itemPhotos',
                render: (_: unknown, i: RecordLine) => {
                  const c = value.conditions[i.code]
                  if (!c || c === 'OK') return null
                  const files = value.itemPhotos?.[i.code] ?? []
                  return (
                    <Upload
                      listType="picture"
                      accept="image/jpeg,image/png,image/webp"
                      maxCount={3}
                      fileList={files}
                      onChange={({ fileList }) => onChange({ ...value, itemPhotos: { ...value.itemPhotos, [i.code]: fileList } })}
                      customRequest={uploadPhoto}
                    >
                      {files.length < 3 && <Button size="small">Thêm ảnh</Button>}
                    </Upload>
                  )
                },
              }]
            : []),
        ]}
      />
      </div>
      ))}
      <Typography.Paragraph style={{ marginTop: 16, marginBottom: 8 }}>Ảnh (tối đa 10, JPEG/PNG/WebP, mỗi ảnh ≤ 5 MB)</Typography.Paragraph>
      <Upload
        listType="picture-card"
        accept="image/jpeg,image/png,image/webp"
        multiple
        maxCount={10}
        fileList={value.photos}
        onChange={({ fileList }) => onChange({ ...value, photos: fileList })}
        customRequest={uploadPhoto}
      >
        {value.photos.length < 10 && '+ Thêm ảnh'}
      </Upload>
    </>
  )
}
