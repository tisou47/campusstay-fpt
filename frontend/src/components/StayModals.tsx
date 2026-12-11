import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Descriptions, Divider, Input, InputNumber, Modal, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { BOOKING_STATUS, json, type Booking, type InspectionRecord, type Settlement } from '../api/types'
import { formatVnd, moneyInput } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { useDisputeHours } from '../lib/useDisputeHours'
import { InspectionForm, emptyInspection, recordBody, type InspectionValue } from './InspectionForm'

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
      <InspectionForm value={value} onChange={setValue} />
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
  const [preview, setPreview] = useState<Settlement | null>(null)
  const unused = booking?.status === 'ASSIGNED'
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
  const body = () => (unused ? {} : { ...recordBody(value), note, damageAmount: damage ?? undefined, damageReason: reason || undefined })
  const close = () => {
    setValue(emptyInspection)
    setNote('')
    setDamage(null)
    setReason('')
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
      okButtonProps={{ disabled: uploading || (preview !== null && overstayMissing) }}
      destroyOnHidden
    >
      {booking && <Typography.Paragraph strong>{bookingLabel(booking)}</Typography.Paragraph>}
      {unused ? (
        <Alert type="warning" showIcon title="Sinh viên chưa nhận phòng: booking sẽ bị hủy, tiền phòng hoàn theo tỷ lệ cấu hình tính từ ngày bắt đầu kỳ, tiền cọc hoàn đủ." />
      ) : (
        <>
          {overstay && <Alert type="warning" showIcon style={{ marginBottom: 12 }} title="Sinh viên đang ở quá hạn: cần ít nhất một ảnh và lý do trả phòng hộ (tối thiểu 20 ký tự) ở ô ghi chú." />}
          {baseline.length === 0 && <Alert type="info" showIcon style={{ marginBottom: 12 }} title="Không có biên bản nhận phòng: hệ thống không tự tính hư hỏng, hãy nhập số tiền và lý do nếu có." />}
          <InspectionForm value={value} baseline={baseline} onChange={(v) => { setValue(v); setPreview(null) }} />
          <Input.TextArea style={{ marginTop: 12 }} rows={2} maxLength={1000} placeholder={overstay ? 'Lý do trả phòng hộ (bắt buộc, tối thiểu 20 ký tự)' : 'Ghi chú biên bản'} value={note} onChange={(e) => setNote(e.target.value)} />
          <Divider />
          <Space wrap align="start">
            <span>Tiền hư hỏng (để trống = theo hệ thống):</span>
            <InputNumber<number> min={0} style={{ width: 180 }} {...moneyInput} value={damage} onChange={(v) => { setDamage(v); setPreview(null) }} />
            <Input style={{ width: 360 }} maxLength={500} placeholder="Lý do (bắt buộc khi sửa số tiền)" value={reason} onChange={(e) => { setReason(e.target.value); setPreview(null) }} />
          </Space>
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
      <Descriptions.Item label="Tiền cọc đang giữ">{formatVnd(s.depositAmount)}</Descriptions.Item>
      <Descriptions.Item label="Hư hỏng (hệ thống tính)">{formatVnd(s.defaultDamage)}</Descriptions.Item>
      <Descriptions.Item label="Hư hỏng tính cho sinh viên">{formatVnd(s.damageAmount)}</Descriptions.Item>
      {Number(s.overstayAmount ?? 0) > 0 && (
        <Descriptions.Item label={`Tiền ở quá hạn (${s.overstayDays} ngày)`}>{formatVnd(s.overstayAmount!)}</Descriptions.Item>
      )}
      <Descriptions.Item label="Nợ điện nước / chênh lệch giá chưa trả">{formatVnd(s.unpaidUtilityAmount)}</Descriptions.Item>
      <Descriptions.Item label="Hoàn tiền phòng">{formatVnd(s.roomRefundAmount)}</Descriptions.Item>
      <Descriptions.Item label={s.continuing ? 'Cọc' : 'Hoàn cọc'}>
        {s.continuing ? 'Giữ lại (sinh viên còn ở kỳ sau)' : formatVnd(s.refundAmount)}
      </Descriptions.Item>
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
