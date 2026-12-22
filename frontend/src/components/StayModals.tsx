import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Descriptions, Divider, Input, InputNumber, Modal, Select, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { BOOKING_STATUS, json, type Booking, type ClockInfo, type InspectionRecord, type LeaveReason, type Settlement } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { businessDay, formatVnd, moneyInput } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { useDisputeHours } from '../lib/useDisputeHours'
import { InspectionForm, emptyInspection, recordBody, type InspectionValue } from './InspectionForm'

/** Lát 23: why a student leaves before the term ends; each reason has its own refund percent (Cấu hình). */
export const LEAVE_REASON: Record<LeaveReason, string> = {
  VOLUNTARY: 'Tự xin rời, bảo lưu, thôi học',
  DISCIPLINE: 'Kỷ luật, chấm dứt dịch vụ',
  SCHOOL: 'Lý do khách quan từ nhà trường',
}

/** The business day, or null until the server clock is known. */
export function useBusinessDay(): string | null {
  const { data: clock } = useQuery({ queryKey: ['clock'], queryFn: () => api<ClockInfo>('/clock') })
  return clock?.now ? businessDay(clock) : null
}

/**
 * Only a dorm manager or an admin may pick the school's reason (BA 13/12/2026); the backend enforces it. `locked`: a
 * decision to leave the dorm has settled the reason, nobody picks another.
 */
export function LeaveReasonSelect({ value, locked, onChange }: { value: LeaveReason | null; locked: boolean; onChange: (v: LeaveReason) => void }) {
  const canSchool = useHasRole('DORM_MANAGER', 'SUPER_ADMIN') || locked
  const options = (Object.keys(LEAVE_REASON) as LeaveReason[]).filter((r) => canSchool || r !== 'SCHOOL')
    .map((r) => ({ value: r, label: LEAVE_REASON[r] }))
  return (
    <Space wrap align="center" style={{ marginTop: 12 }}>
      <span>Lý do rời trước hạn:</span>
      <Select<LeaveReason> className="leave-reason" style={{ width: 320 }} placeholder="Chọn lý do (bắt buộc)"
        value={value ?? undefined} onChange={onChange} options={options} disabled={locked} />
      {locked && <Typography.Text type="secondary">Theo quyết định buộc rời</Typography.Text>}
    </Space>
  )
}

export function bookingLabel(b: Booking) {
  return `${b.studentCode} — ${b.fullName} · ${b.buildingCode}-${b.roomNumber} / ${b.bedLabel} · kỳ ${b.termName}`
}

/** Check-in with its record. */
export function CheckInModal({ booking, onClose }: { booking: Booking | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [value, setValue] = useState<InspectionValue>(emptyInspection)
  const [note, setNote] = useState('')
  const close = () => {
    setValue(emptyInspection)
    setNote('')
    onClose()
  }
  const checkIn = useMutation({
    mutationFn: () => api<Booking>(`/admin/bookings/${booking!.id}/check-in`, json('POST', { ...recordBody(value), note })),
    onSuccess: () => {
      message.success('Đã nhận phòng')
      qc.invalidateQueries({ queryKey: ['stays'] })
      close()
    },
    onError,
  })
  const uploading = value.photos.some((p) => p.status === 'uploading')
  return (
    <Modal title="Nhận phòng (check-in)" open={booking !== null} width={900} onCancel={close} okText="Xác nhận nhận phòng"
      onOk={() => checkIn.mutate()} confirmLoading={checkIn.isPending} okButtonProps={{ disabled: uploading }} destroyOnHidden>
      {booking && <Typography.Paragraph strong>{bookingLabel(booking)}</Typography.Paragraph>}
      <Typography.Paragraph type="secondary">Mục hỏng hoặc mất lúc nhận phòng là có sẵn từ trước, không tính cho sinh viên.</Typography.Paragraph>
      {booking && <InspectionForm bookingId={booking.id} value={value} onChange={setValue} />}
      <Input.TextArea style={{ marginTop: 12 }} rows={2} maxLength={1000} placeholder="Ghi chú biên bản" value={note} onChange={(e) => setNote(e.target.value)} />
    </Modal>
  )
}

/**
 * Check-out: the record compared with the check-in one, then the settlement the server computes, shown before the
 * clerk confirms. For a forced leave of a booking never moved into, no record is needed.
 */
export function CheckOutModal({ booking, onClose }: { booking: Booking | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [value, setValue] = useState<InspectionValue>(emptyInspection)
  const [note, setNote] = useState('')
  const [damage, setDamage] = useState<number | null>(null)
  const [reason, setReason] = useState('')
  const [picked, setLeaveReason] = useState<LeaveReason | null>(null)
  const leaveReason = booking?.terminationReason ?? picked
  const [preview, setPreview] = useState<Settlement | null>(null)
  const unused = booking?.status === 'ASSIGNED'
  const today = useBusinessDay()
  const early = !unused && booking !== null && today !== null && today < booking.endDate
  // Slice 14 spec 5.3: checking out an overstayer for them needs a photo and a reason (backend: 20 characters).
  const overstay = booking?.status === 'OVERSTAY'
  const overstayMissing = overstay && (value.photos.length === 0 || note.trim().length < 20)
  const disputeHours = useDisputeHours()
  const { data: records } = useQuery({
    queryKey: ['stays', 'records', booking?.id],
    queryFn: () => api<InspectionRecord[]>(`/admin/bookings/${booking!.id}/inspections`),
    enabled: booking !== null && !unused,
  })
  const baseline = records?.find((r) => r.kind === 'CHECK_IN')?.items ?? []
  const body = () => (unused ? {} : { ...recordBody(value), note, damageAmount: damage ?? undefined, damageReason: reason || undefined,
    leaveReason: early ? leaveReason ?? undefined : undefined })
  const close = () => {
    setValue(emptyInspection)
    setNote('')
    setDamage(null)
    setReason('')
    setLeaveReason(null)
    setPreview(null)
    onClose()
  }
  const calc = useMutation({
    mutationFn: () => api<Settlement>(`/admin/bookings/${booking!.id}/check-out/preview`, json('POST', body())),
    onSuccess: setPreview,
    onError,
  })
  const confirm = useMutation({
    mutationFn: () => api<Settlement>(`/admin/bookings/${booking!.id}/check-out`, json('POST', body())),
    onSuccess: (s) => {
      message.success(s.bookingStatus === 'CANCELLED' ? 'Đã hủy booking và lập khoản hoàn'
        : `Đã gửi bảng kê. Sinh viên có ${disputeHours} giờ để đồng ý; hệ thống quyết toán sau đó`, 8)
      qc.invalidateQueries({ queryKey: ['stays'] })
      qc.invalidateQueries({ queryKey: ['payments'] })
      close()
    },
    onError,
  })
  const uploading = value.photos.some((p) => p.status === 'uploading')
  return (
    <Modal
      title={unused ? 'Hủy booking (buộc rời, chưa nhận phòng)' : 'Trả phòng (check-out)'}
      open={booking !== null}
      width={960}
      onCancel={close}
      okText={preview ? (unused ? 'Xác nhận' : 'Lập biên bản và gửi bảng kê') : 'Tính quyết toán'}
      onOk={() => (preview ? confirm.mutate() : calc.mutate())}
      confirmLoading={calc.isPending || confirm.isPending}
      okButtonProps={{ disabled: uploading || (early && leaveReason === null) || (preview !== null && overstayMissing) }}
      destroyOnHidden
    >
      {booking && <Typography.Paragraph strong>{bookingLabel(booking)}</Typography.Paragraph>}
      {unused ? (
        <Alert type="warning" showIcon title="Sinh viên chưa nhận phòng: booking sẽ bị hủy, tiền phòng hoàn theo tỷ lệ cấu hình tính từ ngày bắt đầu kỳ." />
      ) : (
        <>
          {overstay && <Alert type="warning" showIcon style={{ marginBottom: 12 }} title="Sinh viên đang ở quá hạn: cần ít nhất một ảnh và lý do trả phòng hộ (tối thiểu 20 ký tự) ở ô ghi chú." />}
          {baseline.length === 0 && <Alert type="info" showIcon style={{ marginBottom: 12 }} title="Không có biên bản nhận phòng: hệ thống không tự tính hư hỏng, hãy nhập số tiền và lý do nếu có." />}
          {booking && <InspectionForm bookingId={booking.id} value={value} baseline={baseline} onChange={(v) => { setValue(v); setPreview(null) }} />}
          <Input.TextArea style={{ marginTop: 12 }} rows={2} maxLength={1000} placeholder={overstay ? 'Lý do trả phòng hộ (bắt buộc, tối thiểu 20 ký tự)' : 'Ghi chú biên bản'} value={note} onChange={(e) => setNote(e.target.value)} />
          <Divider />
          <Space wrap align="start">
            <span>Tiền hư hỏng (để trống = theo hệ thống):</span>
            <InputNumber<number> min={0} style={{ width: 180 }} {...moneyInput} value={damage} onChange={(v) => { setDamage(v); setPreview(null) }} />
            <Input style={{ width: 360 }} maxLength={500} placeholder="Lý do (bắt buộc khi sửa số tiền)" value={reason} onChange={(e) => { setReason(e.target.value); setPreview(null) }} />
          </Space>
          {early && <LeaveReasonSelect value={leaveReason} locked={!!booking?.terminationReason} onChange={(v) => { setLeaveReason(v); setPreview(null) }} />}
        </>
      )}
      {preview && <SettlementTable s={preview} statement={!unused} />}
      {preview && !unused && (
        <Alert type="info" showIcon style={{ marginTop: 12 }}
          title={`Bảng kê gửi cho sinh viên; sinh viên có ${disputeHours} giờ để đồng ý, quá hạn hệ thống tự quyết toán. Chưa ghi khoản hoàn nào lúc này.`} />
      )}
    </Modal>
  )
}

/** statement: the expected statement sent to the student (slice 13), not a settlement already written. */
export function SettlementTable({ s, statement }: { s: Settlement; statement?: boolean }) {
  return (
    <Descriptions style={{ marginTop: 16 }} title={statement ? 'Bảng kê dự kiến' : 'Quyết toán'} column={1} size="small" bordered>
      {!statement && <Descriptions.Item label="Trạng thái sau khi xác nhận">{BOOKING_STATUS[s.bookingStatus].label}</Descriptions.Item>}
      {/* Deposit rows only for settlements from before lát 23 (BR-TT-03); new ones are always 0. */}
      {Number(s.depositAmount) > 0 && <Descriptions.Item label="Tiền cọc đang giữ">{formatVnd(s.depositAmount)}</Descriptions.Item>}
      <Descriptions.Item label="Hư hỏng (hệ thống tính)">{formatVnd(s.defaultDamage)}</Descriptions.Item>
      <Descriptions.Item label="Hư hỏng tính cho sinh viên">{formatVnd(s.damageAmount)}</Descriptions.Item>
      {Number(s.overstayAmount ?? 0) > 0 && (
        <Descriptions.Item label={`Tiền ở quá hạn (${s.overstayDays} ngày)`}>{formatVnd(s.overstayAmount!)}</Descriptions.Item>
      )}
      {!(Number(s.unpaidUtilityAmount) > 0) && <Descriptions.Item label="Điện nước">Điện nước tính sau khi kết thúc kỳ</Descriptions.Item>}
      {/* Utility debt taken from the deposit: settlements from before lát 23 only. */}
      {Number(s.unpaidUtilityAmount) > 0 && (
        <Descriptions.Item label="Nợ điện nước / chênh lệch giá trừ vào cọc">{formatVnd(s.unpaidUtilityAmount)}</Descriptions.Item>
      )}
      {s.leaveReason && <Descriptions.Item label="Lý do rời trước hạn">{LEAVE_REASON[s.leaveReason]}</Descriptions.Item>}
      <Descriptions.Item label="Hoàn tiền phòng">{formatVnd(s.roomRefundAmount)}</Descriptions.Item>
      {Number(s.depositAmount) > 0 && (
        <Descriptions.Item label={s.continuing ? 'Cọc' : 'Hoàn cọc'}>
          {s.continuing ? 'Giữ lại (sinh viên còn ở kỳ sau)' : formatVnd(s.refundAmount)}
        </Descriptions.Item>
      )}
      <Descriptions.Item label="Hóa đơn bồi thường">
        {Number(s.damageInvoiceAmount) > 0 ? <Typography.Text type="danger">{formatVnd(s.damageInvoiceAmount)} (hạn 14 ngày)</Typography.Text> : 'Không'}
      </Descriptions.Item>
      {Number(s.overstayInvoiceAmount ?? 0) > 0 && (
        <Descriptions.Item label="Hóa đơn tiền ở quá hạn">
          <Typography.Text type="danger">{formatVnd(s.overstayInvoiceAmount!)} (hạn 14 ngày)</Typography.Text>
        </Descriptions.Item>
      )}
    </Descriptions>
  )
}
