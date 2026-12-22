import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Col, Divider, Drawer, Input, InputNumber, Row, Space, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { CONDITION, json, type InspectionRecord, type LeaveReason, type RecordItem, type ReviewDetail, type Settlement } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { moneyInput } from '../lib/format'
import { bookingStatusLabel, vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { useDisputeHours } from '../lib/useDisputeHours'
import { DoorCodeModal } from './DoorCodeModal'
import { InspectionForm, emptyInspection, itemPhotoIds, recordBody, type InspectionValue } from './InspectionForm'
import { PhotoThumbs } from './PhotoThumbs'
import { LeaveReasonSelect, SettlementTable, bookingLabel } from './StayModals'

const ROLE_LABEL = { STUDENT: 'sinh viên lập', STAFF: 'nhân viên lập', AUTO: 'tự chốt' } as const

/** One record: items with their condition, note and photos, then the overview photos. */
function RecordColumn({ title, record }: { title: string; record: InspectionRecord | null }) {
  if (!record) return <Alert type="info" showIcon title={`${title}: chưa có`} />
  const itemPhotoIds = new Set(Object.values(record.itemPhotos ?? {}).flat())
  return (
    <>
      <Typography.Title level={5}>
        {title} <Typography.Text type="secondary">({ROLE_LABEL[record.submittedByRole]}, {vnTime(record.createdAt)})</Typography.Text>
      </Typography.Title>
      <Table<RecordItem>
        rowKey="code"
        size="small"
        pagination={false}
        dataSource={record.items}
        columns={[
          { title: 'Mục', dataIndex: 'name' },
          { title: 'Tình trạng', dataIndex: 'condition', render: (c: RecordItem['condition']) => <Tag color={CONDITION[c].color}>{CONDITION[c].label}</Tag> },
          {
            title: 'Ghi chú / ảnh',
            key: 'note',
            render: (_: unknown, i: RecordItem) => (
              <>
                {i.note}
                <PhotoThumbs ids={record.itemPhotos?.[i.code] ?? []} />
              </>
            ),
          },
        ]}
      />
      {record.note && <Typography.Paragraph style={{ marginTop: 8 }}>Ghi chú: {record.note}</Typography.Paragraph>}
      <Typography.Paragraph style={{ marginTop: 8, marginBottom: 4 }}>Ảnh toàn cảnh</Typography.Paragraph>
      <PhotoThumbs ids={record.photoIds.filter((id) => !itemPhotoIds.has(id))} />
    </>
  )
}

/** The student's check-out record pre-filled as the clerk's starting point. */
function fromRecord(record: InspectionRecord | null): InspectionValue {
  if (!record) return emptyInspection
  return {
    conditions: Object.fromEntries(record.items.map((i) => [i.code, i.condition])),
    notes: Object.fromEntries(record.items.filter((i) => i.note).map((i) => [i.code, i.note as string])),
    photos: [],
  }
}

/**
 * Slice 13 spec 6.3: the clerk checks a room a student left. Both records side by side; the clerk agrees or adds
 * damage (with photos), sees the statement, confirms it, and changes the door code. Once confirmed: read only.
 */
export function RoomCheckDrawer({ bookingId, room, onClose }: {
  bookingId: number | null
  room: { id: number; label: string } | null
  onClose: () => void
}) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const canWrite = useHasRole('DORM_STAFF', 'DORM_MANAGER')
  const disputeHours = useDisputeHours()
  // null until the clerk edits: the student's check-out record is the starting point.
  const [edited, setValue] = useState<InspectionValue | null>(null)
  const [note, setNote] = useState('')
  const [damage, setDamage] = useState<number | null>(null)
  const [reason, setReason] = useState('')
  const [picked, setLeaveReason] = useState<LeaveReason | null>(null)
  const [preview, setPreview] = useState<Settlement | null>(null)
  const [doorCode, setDoorCode] = useState(false)
  const { data, isLoading } = useQuery({
    queryKey: ['checkout-review', bookingId],
    queryFn: () => api<ReviewDetail>(`/admin/bookings/${bookingId}/checkout-review`),
    enabled: bookingId !== null,
  })
  const value = edited ?? fromRecord(data?.checkOut ?? null)
  const leaveReason = data?.booking.terminationReason ?? picked
  const close = () => {
    setValue(null)
    setNote('')
    setDamage(null)
    setReason('')
    setLeaveReason(null)
    setPreview(null)
    onClose()
  }
  // Lát 23: leaving before the term ends needs a reason; the leave day is the one the student checked out.
  const early = !!data?.booking.checkOutDate && data.booking.checkOutDate < data.booking.endDate
  const body = () => ({ ...recordBody(value), itemPhotoIds: itemPhotoIds(value), note, damageAmount: damage ?? undefined,
    damageReason: reason || undefined,
    leaveReason: early ? leaveReason ?? undefined : undefined })
  const edit = (f: () => void) => {
    f()
    setPreview(null)
  }
  const calc = useMutation({
    mutationFn: () => api<Settlement>(`/admin/bookings/${bookingId}/checkout-review/preview`, json('POST', body())),
    onSuccess: setPreview,
    onError,
  })
  const confirm = useMutation({
    mutationFn: () => api<ReviewDetail>(`/admin/bookings/${bookingId}/checkout-review`, json('POST', body())),
    onSuccess: (d) => {
      message.success(`Đã gửi bảng kê. Sinh viên có ${disputeHours} giờ để đồng ý; hệ thống quyết toán sau đó`, 8)
      qc.setQueryData(['checkout-review', bookingId], d)
      qc.invalidateQueries({ queryKey: ['tasks'] })
      qc.invalidateQueries({ queryKey: ['stays'] })
    },
    onError,
  })
  const pending = data?.booking.status === 'CHECKOUT_PENDING'
  const uploading = [...value.photos, ...Object.values(value.itemPhotos ?? {}).flat()].some((p) => p.status === 'uploading')

  return (
    <Drawer
      title={`Kiểm tra trả phòng ${room?.label ?? ''}`}
      open={bookingId !== null}
      size="min(1280px, 100vw)"
      onClose={close}
      loading={isLoading}
      destroyOnHidden
      extra={canWrite && room && <Button onClick={() => setDoorCode(true)}>Đổi mã cửa</Button>}
    >
      {data && (
        <>
          <Typography.Paragraph strong>
            {bookingLabel(data.booking)} · <Tag>{bookingStatusLabel(data.booking.status)}</Tag>
            {data.booking.checkOutDate && <> · rời phòng {data.booking.checkOutDate.split('-').reverse().join('/')}</>}
          </Typography.Paragraph>
          <Row gutter={24}>
            <Col xs={24} lg={12}><RecordColumn title="Biên bản nhận phòng" record={data.checkIn} /></Col>
            <Col xs={24} lg={12}><RecordColumn title="Biên bản trả phòng" record={data.checkOut} /></Col>
          </Row>
          <Divider />
          {data.review ? (
            <>
              <Alert type="success" showIcon title={`Đã xác nhận lúc ${vnTime(data.review.reviewedAt)}. Hạn sinh viên đồng ý: ${vnTime(data.review.dueAt)}.`} />
              <SettlementTable s={data.review.statement} statement />
              {data.review.damageReason && <Typography.Paragraph style={{ marginTop: 8 }}>Lý do sửa tiền hư hỏng: {data.review.damageReason}</Typography.Paragraph>}
              <PhotoThumbs ids={data.review.photoIds} />
            </>
          ) : pending && canWrite ? (
            <>
              <Typography.Title level={5}>Xác nhận kiểm tra</Typography.Title>
              <Typography.Paragraph type="secondary">
                Đã điền sẵn theo biên bản của sinh viên. Mục hỏng hoặc mất nhân viên thêm phải kèm ảnh của chính mục đó.
              </Typography.Paragraph>
              <InspectionForm bookingId={data.booking.id} value={value} baseline={data.checkIn?.items ?? []} itemPhotos onChange={(v) => edit(() => setValue(v))} />
              <Input.TextArea style={{ marginTop: 12 }} rows={2} maxLength={1000} placeholder="Ghi chú kiểm tra" value={note}
                onChange={(e) => edit(() => setNote(e.target.value))} />
              <Space wrap align="start" style={{ marginTop: 12 }}>
                <span>Tiền hư hỏng (để trống = theo hệ thống):</span>
                <InputNumber<number> min={0} style={{ width: 180 }} {...moneyInput} value={damage} onChange={(v) => edit(() => setDamage(v))} />
                <Input style={{ width: 360 }} maxLength={500} placeholder="Lý do (bắt buộc khi sửa số tiền)" value={reason}
                  onChange={(e) => edit(() => setReason(e.target.value))} />
              </Space>
              {early && <LeaveReasonSelect value={leaveReason} locked={!!data.booking.terminationReason} onChange={(v) => edit(() => setLeaveReason(v))} />}
              {preview && <SettlementTable s={preview} statement />}
              <Space style={{ marginTop: 16 }}>
                <Button onClick={() => calc.mutate()} loading={calc.isPending} disabled={uploading || (early && leaveReason === null)}>Tính bảng kê</Button>
                <Button type="primary" onClick={() => confirm.mutate()} loading={confirm.isPending} disabled={!preview || uploading}>
                  Xác nhận kiểm tra
                </Button>
              </Space>
            </>
          ) : (
            <Alert type="info" showIcon title="Chưa có bảng kê cho lượt trả phòng này." />
          )}
        </>
      )}
      <DoorCodeModal room={doorCode ? room : null} onClose={() => setDoorCode(false)} />
    </Drawer>
  )
}
