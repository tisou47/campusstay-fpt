import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Drawer, Input, Radio, Space, Typography, Upload, type UploadFile } from 'antd'
import { useState } from 'react'
import { api, ApiErrorResponse } from '../api/client'
import { json, type CheckLine, type CheckRoom, type CheckRoomForm, type Condition } from '../api/types'
import { ASSET_CONDITION, assetConditionOptions } from '../lib/asset'
import { useApiError } from '../lib/useApiError'
import { uploadPhoto } from './InspectionForm'
import { PhotoThumbs } from './PhotoThumbs'
import { QueryState } from './ui/QueryState'
import { StatusTag } from './ui/StatusTag'

/** What the clerk chose for a thing, and what the register said when they did: once it says otherwise, the choice is void. */
interface Edit {
  before: Condition
  condition: Condition
  note: string
}

const thing = (l: CheckLine) => (l.bedLabel ? `${l.itemName} ${l.bedLabel}` : l.itemName)
const photoId = (f: UploadFile) => (f.response as { id: string }).id

/** One room's things against the register: everything is prefilled, the clerk changes only what differs. */
export function CheckRoomDrawer({ runId, room, editable, onClose }: { runId: number; room: CheckRoom | null; editable: boolean; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [edits, setEdits] = useState<Record<number, Edit>>({})
  const [note, setNote] = useState<string | null>(null) // null: as loaded
  const [photos, setPhotos] = useState<UploadFile[] | null>(null)
  const path = `/admin/check-runs/${runId}/rooms/${room?.roomId}`
  const form = useQuery({ queryKey: ['check-runs', 'room', runId, room?.roomId], queryFn: () => api<CheckRoomForm>(path), enabled: room !== null })

  const lines = form.data?.lines ?? []
  const current = (l: CheckLine): { condition: Condition; note: string } =>
    (edits[l.assetId]?.before === l.before ? edits[l.assetId] : { condition: l.condition, note: l.note ?? '' })
  const stale = lines.filter((l) => edits[l.assetId] && edits[l.assetId].before !== l.before)
  const needsNote = (l: CheckLine) => {
    const c = current(l)
    return c.condition !== l.before && c.condition !== 'OK' && c.note.trim() === ''
  }
  const files = photos ?? (form.data?.photoIds ?? []).map((id, i): UploadFile => ({ uid: id, name: `Ảnh ${i + 1}`, status: 'done', response: { id } }))
  const roomNote = note ?? form.data?.note ?? ''
  const dirty = note !== null || photos !== null || Object.keys(edits).length > 0

  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['check-runs'] })
    qc.invalidateQueries({ queryKey: ['assets'] })
    qc.invalidateQueries({ queryKey: ['maintenance'] })
  }
  const save = useMutation({
    mutationFn: () => api<CheckRoomForm>(path, json('PUT', {
      items: lines.map((l) => ({ assetId: l.assetId, before: l.before, condition: current(l).condition, note: current(l).note.trim() || null })),
      note: roomNote.trim() || null,
      photoIds: files.filter((f) => f.status === 'done').map(photoId),
    })),
    onSuccess: (saved) => {
      const had = new Set(lines.filter((l) => l.requestId).map((l) => l.assetId))
      const opened = saved.lines.filter((l) => l.requestId && !had.has(l.assetId)).length
      message.success(`Đã lưu phòng ${saved.room.roomLabel}${opened ? `, mở ${opened} phiếu sửa chữa` : ''}`)
      onClose()
    },
    onError: (e) => {
      onError(e)
      if (e instanceof ApiErrorResponse && e.code === 'ASSETS_CHANGED') form.refetch()
    },
    onSettled: refresh,
  })
  const skip = useMutation({
    mutationFn: () => api<CheckRoomForm>(`${path}/unreachable`, json('POST')),
    onSuccess: () => {
      message.success('Đã ghi không vào được phòng')
      onClose()
    },
    onError,
    onSettled: refresh,
  })
  const edit = (l: CheckLine, patch: Partial<Edit>) => setEdits({ ...edits, [l.assetId]: { ...current(l), ...patch, before: l.before } })

  // Shared things first, then bed by bed: the way one walks through a room.
  const places = [null, ...new Set(lines.flatMap((l) => (l.bedLabel ? [l.bedLabel] : [])))].filter((b) => lines.some((l) => l.bedLabel === b))
  const missing = lines.some(needsNote)
  const uploading = files.some((f) => f.status === 'uploading')

  return (
    <Drawer open={room !== null} onClose={onClose} size="large" maskClosable={!dirty} title={room && `Kiểm phòng ${room.roomLabel}`}
      footer={editable && form.data && (
        <Space wrap>
          <Button type="primary" disabled={missing || uploading} loading={save.isPending} onClick={() => save.mutate()}>Lưu phòng</Button>
          {form.data.room.status === 'PENDING' && <Button loading={skip.isPending} onClick={() => skip.mutate()}>Không vào được</Button>}
          {missing && <Typography.Text type="danger">Món hỏng hoặc mất phải có ghi chú.</Typography.Text>}
        </Space>
      )}>
      <QueryState query={form} errorText="Không tải được đồ đạc của phòng." isEmpty={(d) => d.lines.length === 0}
        empty={editable ? 'Sổ tài sản của phòng chưa có món nào. Vẫn lưu được để ghi là đã kiểm.' : 'Phòng này chưa được kiểm trong đợt.'}>
        {() => (
          <Space orientation="vertical" size="large" style={{ width: '100%' }}>
            {stale.length > 0 && <Alert type="warning" showIcon title={`Sổ vừa đổi, hãy xem lại: ${stale.map(thing).join(', ')}`} />}
            {places.map((bed) => (
              <section key={bed ?? 'shared'}>
                <Typography.Title level={5}>{bed ? `Giường ${bed}` : 'Đồ dùng chung'}</Typography.Title>
                {lines.filter((l) => l.bedLabel === bed).map((l) => (
                  <LineRow key={l.assetId} line={l} value={current(l)} editable={editable} invalid={needsNote(l)} onChange={(p) => edit(l, p)} />
                ))}
              </section>
            ))}
            <section>
              <Typography.Title level={5}>Ghi chú và ảnh</Typography.Title>
              {editable
                ? <Input.TextArea aria-label="Ghi chú của phòng" placeholder="Ghi chú chung, không bắt buộc" rows={2} maxLength={500} value={roomNote} onChange={(e) => setNote(e.target.value)} />
                : <Typography.Paragraph style={{ whiteSpace: 'pre-wrap' }}>{form.data?.note ?? 'Không có ghi chú.'}</Typography.Paragraph>}
              <div style={{ marginTop: 12 }}><PhotoThumbs ids={form.data?.photoIds ?? []} /></div>
              {editable && (
                <Upload listType="picture" accept="image/jpeg,image/png,image/webp" multiple maxCount={10} fileList={files} customRequest={uploadPhoto}
                  onChange={({ fileList }) => setPhotos(fileList)}>
                  {files.length < 10 && <Button style={{ marginTop: 8 }}>Thêm ảnh (tối đa 10)</Button>}
                </Upload>
              )}
            </section>
          </Space>
        )}
      </QueryState>
    </Drawer>
  )
}

function LineRow({ line, value, editable, invalid, onChange }: {
  line: CheckLine; value: { condition: Condition; note: string }; editable: boolean; invalid: boolean; onChange: (p: Partial<Edit>) => void
}) {
  const changed = value.condition !== line.before
  return (
    <div style={{ padding: '8px 0', borderBottom: '1px solid rgba(5, 5, 5, 0.06)' }}>
      <Space wrap style={{ width: '100%', justifyContent: 'space-between' }}>
        <span>
          {line.itemName} <Typography.Text type="secondary">{line.assetCode}</Typography.Text>
          {line.requestCode && <> <StatusTag tone="info">{line.requestCode}</StatusTag></>}
        </span>
        {editable ? (
          <Radio.Group aria-label={`Tình trạng ${thing(line)}`} optionType="button" value={value.condition} options={assetConditionOptions}
            onChange={(e) => onChange({ condition: e.target.value })} />
        ) : (
          <span>
            {changed && `${ASSET_CONDITION[line.before].label} → `}
            <StatusTag tone={ASSET_CONDITION[value.condition].tone}>{ASSET_CONDITION[value.condition].label}</StatusTag>
          </span>
        )}
      </Space>
      {editable && (value.condition !== 'OK' || changed) && (
        <Input aria-label={`Ghi chú ${thing(line)}`} style={{ marginTop: 8 }} maxLength={500} status={invalid ? 'error' : undefined}
          placeholder={changed && value.condition !== 'OK' ? 'Ghi chú (bắt buộc): hỏng thế nào' : 'Ghi chú'} value={value.note}
          onChange={(e) => onChange({ note: e.target.value })} />
      )}
      {!editable && value.note && <div><Typography.Text type="secondary">{value.note}</Typography.Text></div>}
    </div>
  )
}
