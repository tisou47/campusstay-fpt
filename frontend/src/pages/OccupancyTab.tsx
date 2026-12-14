import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Checkbox, Input, Modal, Select, Space, Typography } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { StatusTag } from '../components/ui/StatusTag'
import { bookingStatusTone } from '../lib/tasks'
import { useState } from 'react'
import { api } from '../api/client'
import { BOOKING_STATUS, json, type Booking, type BookingStatus, type TransferResult, type TransferTarget } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { InspectionForm, emptyInspection, recordBody, type InspectionValue } from '../components/InspectionForm'
import { bookingLabel } from '../components/StayModals'
import { formatVnd } from '../lib/format'
import { fmtDate } from './TermsPage'
import { useApiError } from '../lib/useApiError'

const statusOptions = (Object.keys(BOOKING_STATUS) as BookingStatus[]).map((s) => ({ value: s, label: BOOKING_STATUS[s].label }))

/** "Đang ở": the term's bookings, filterable by status; the manager moves a student to another bed. */
export function OccupancyTab({ termId }: { termId: number }) {
  const canTransfer = useHasRole('DORM_MANAGER')
  const [status, setStatus] = useState<BookingStatus | undefined>()
  const [moving, setMoving] = useState<Booking | null>(null)
  const { data, isLoading } = useQuery({
    queryKey: ['stays', 'term', termId, status],
    queryFn: () => api<Booking[]>(`/admin/terms/${termId}/bookings${status ? `?status=${status}` : ''}`),
  })
  return (
    <>
      <Select allowClear placeholder="Lọc trạng thái" style={{ width: 240, marginBottom: 16 }} options={statusOptions} value={status} onChange={setStatus} />
      <DataTable rowKey="id" size="small" loading={isLoading} dataSource={data} pagination={{ pageSize: 50, showSizeChanger: false }}
        columns={[
          { title: 'MSSV', dataIndex: 'studentCode' },
          { title: 'Họ tên', dataIndex: 'fullName' },
          { title: 'Phòng / giường', key: 'bed', render: (_: unknown, b: Booking) => `${b.buildingCode}-${b.roomNumber} / ${b.bedLabel}` },
          { title: 'Loại phòng', dataIndex: 'roomTypeName' },
          { title: 'Trạng thái', dataIndex: 'status', render: (s: BookingStatus) => <StatusTag tone={bookingStatusTone(s)}>{BOOKING_STATUS[s].label}</StatusTag> },
          { title: 'Ngày vào', dataIndex: 'checkInDate', render: fmtDate },
          { title: 'Ngày ra', dataIndex: 'checkOutDate', render: fmtDate },
          { title: 'Ghi chú', dataIndex: 'note', ellipsis: true },
          ...(canTransfer
            ? [{
                title: '',
                key: 'actions',
                render: (_: unknown, b: Booking) =>
                  (b.status === 'ASSIGNED' || b.status === 'CHECKED_IN') && <Button size="small" onClick={() => setMoving(b)}>Đổi phòng</Button>,
              }]
            : []),
        ]} />
      <TransferModal booking={moving} onClose={() => setMoving(null)} />
    </>
  )
}

function diffText(diff: number) {
  const d = Number(diff)
  if (d > 0) return <Typography.Text type="danger">Thu thêm {formatVnd(d)} (hóa đơn hạn 7 ngày)</Typography.Text>
  if (d < 0) return <Typography.Text type="success">Hoàn {formatVnd(-d)}</Typography.Text>
  return 'Không chênh lệch'
}

function TransferModal({ booking, onClose }: { booking: Booking | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [bed, setBed] = useState<number | null>(null)
  const [reason, setReason] = useState('')
  // Slice 9 §6 item 6: optional check-in record at the new bed, the baseline of the next check-out.
  const [withRecord, setWithRecord] = useState(false)
  const [record, setRecord] = useState<InspectionValue>(emptyInspection)
  const checkedIn = booking?.status === 'CHECKED_IN'
  const { data: targets, isLoading } = useQuery({
    queryKey: ['stays', 'targets', booking?.id],
    queryFn: () => api<TransferTarget[]>(`/admin/bookings/${booking!.id}/transfer-targets`),
    enabled: booking !== null,
  })
  const chosen = targets?.find((t) => t.bedSpaceId === bed)
  const close = () => {
    setBed(null)
    setReason('')
    setWithRecord(false)
    setRecord(emptyInspection)
    onClose()
  }
  const transfer = useMutation({
    mutationFn: () => api<TransferResult>(`/admin/bookings/${booking!.id}/transfer`, json('POST', {
      bedSpaceId: bed,
      reason,
      inspection: checkedIn && withRecord ? recordBody(record) : undefined,
    })),
    onSuccess: (r) => {
      message.success(`Đã chuyển sang ${r.booking.buildingCode}-${r.booking.roomNumber} / ${r.booking.bedLabel}`)
      qc.invalidateQueries({ queryKey: ['stays'] })
      qc.invalidateQueries({ queryKey: ['payments'] })
      close()
    },
    onError,
  })
  return (
    <Modal title="Đổi phòng" open={booking !== null} onCancel={close} okText="Đổi phòng" onOk={() => transfer.mutate()}
      confirmLoading={transfer.isPending} okButtonProps={{ disabled: bed === null || !reason.trim() || (withRecord && record.photos.some((p) => p.status === 'uploading')) }}
      width={withRecord ? 900 : 640} destroyOnHidden>
      {booking && <Typography.Paragraph strong>{bookingLabel(booking)} ({booking.roomTypeName})</Typography.Paragraph>}
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Select showSearch={{ optionFilterProp: 'label' }} style={{ width: '100%' }} loading={isLoading} placeholder="Chọn giường trống" value={bed} onChange={setBed}
          options={(targets ?? []).map((t) => ({
            value: t.bedSpaceId,
            label: `${t.label} — ${t.roomTypeName} (${formatVnd(t.price)}/kỳ, đang có ${t.occupants} người)`,
          }))} />
        {chosen && <Alert type={Number(chosen.diff) > 0 ? 'warning' : 'info'} showIcon title={<>Chênh lệch giá: {diffText(chosen.diff)}</>} />}
        <Input.TextArea rows={2} maxLength={500} placeholder="Lý do đổi phòng (bắt buộc)" value={reason} onChange={(e) => setReason(e.target.value)} />
        {checkedIn && (
          <Checkbox checked={withRecord} onChange={(e) => setWithRecord(e.target.checked)}>
            Lập biên bản nhận phòng ở phòng mới (làm mốc so hư hỏng khi trả phòng)
          </Checkbox>
        )}
        {checkedIn && withRecord && <InspectionForm value={record} onChange={setRecord} />}
      </Space>
    </Modal>
  )
}
