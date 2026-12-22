import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, DatePicker, Form, Input, Modal, Select, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useRef, useState } from 'react'
import { api } from '../api/client'
import { json, type Booking, type TerminationNextTerm, type TerminationReason } from '../api/types'
import { formatVnd } from '../lib/format'
import { TERMINATION_REASON } from '../lib/termination'
import { useApiError } from '../lib/useApiError'
import { bookingLabel } from './StayModals'

interface Draft {
  bookingId: number
  reason: TerminationReason
  note: string
  leaveBy: Dayjs
}

/** Decide, then confirm: next term's applications are cancelled at once and do not come back. A refusal keeps the form. */
export function TerminationFormModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [form] = Form.useForm<Draft>()
  const bookingId = Form.useWatch('bookingId', form)
  const reason = Form.useWatch('reason', form)
  const [q, setQ] = useState('')
  const [stay, setStay] = useState<Booking | null>(null) // the one chosen, kept while the search changes
  const [draft, setDraft] = useState<Draft | null>(null)
  const sending = useRef(false) // two clicks in one frame, before the button shows it is busy
  const found = useQuery({
    queryKey: ['stays', 'front-desk', q],
    queryFn: () => api<Booking[]>(`/admin/front-desk?q=${encodeURIComponent(q)}`),
    enabled: open && q.trim().length >= 2,
  })
  const preview = useQuery({
    queryKey: ['terminations', 'preview', bookingId],
    queryFn: () => api<{ nextTerms: TerminationNextTerm[] }>(`/admin/terminations/preview?bookingId=${bookingId}`),
    enabled: open && !!bookingId,
    gcTime: 0,
  })
  const decide = useMutation({
    mutationFn: (d: Draft) => api('/admin/terminations', json('POST', {
      bookingId: d.bookingId, reason: d.reason, note: d.note, leaveBy: d.leaveBy.format('YYYY-MM-DD'),
    })),
    onSuccess: () => {
      message.success('Đã ra quyết định, sinh viên đã được thông báo')
      form.resetFields()
      setStay(null)
      setQ('')
      onClose()
      for (const key of ['terminations', 'stays']) qc.invalidateQueries({ queryKey: [key] })
    },
    onError,
    onSettled: () => {
      sending.current = false
      setDraft(null)
    },
  })
  const send = () => {
    if (sending.current) return
    sending.current = true
    decide.mutate(draft!)
  }
  const options = (q.trim().length >= 2 ? found.data ?? [] : stay ? [stay] : []).map((b) => ({
    value: b.id, label: bookingLabel(b), disabled: b.status !== 'CHECKED_IN' || !!b.terminationReason,
  }))
  const nextTerms = (
    <>
      {preview.data?.nextTerms.map((t) => (
        <Alert key={t.applicationId} type="warning" showIcon style={{ marginBottom: 12 }}
          title={`Đơn kỳ ${t.termName} sẽ bị hủy${Number(t.refund) > 0 ? `, hoàn ${formatVnd(t.refund)}` : ''}.`} />
      ))}
    </>
  )

  return (
    <>
      <Modal title="Ra quyết định buộc rời" open={open} okText="Tiếp tục" cancelText="Đóng" onOk={() => form.submit()} onCancel={onClose}
        okButtonProps={{ disabled: !!bookingId && !preview.data }}>
        <Form form={form} layout="vertical" onFinish={setDraft}>
          <Form.Item name="bookingId" label="Sinh viên đang ở" rules={[{ required: true, message: 'Chọn sinh viên' }]}
            extra="Chỉ chọn được sinh viên đang ở và chưa có quyết định.">
            <Select showSearch={{ filterOption: false, onSearch: setQ }} aria-label="Sinh viên" placeholder="Nhập MSSV hoặc họ tên"
              loading={found.isFetching} options={options}
              onChange={(id: number) => { setStay(found.data?.find((b) => b.id === id) ?? null); setQ('') }}
              notFoundContent={q.trim().length >= 2 && !found.isFetching ? 'Không tìm thấy sinh viên' : null} />
          </Form.Item>
          {preview.error && <Alert type="error" showIcon style={{ marginBottom: 12 }} title={preview.error.message} />}
          {nextTerms}
          <Form.Item name="reason" label="Lý do" rules={[{ required: true, message: 'Chọn lý do' }]}>
            <Select aria-label="Lý do" options={(Object.keys(TERMINATION_REASON) as TerminationReason[]).map((value) => ({ value, label: TERMINATION_REASON[value] }))} />
          </Form.Item>
          {reason === 'DISCIPLINE' && (
            <Alert type="info" showIcon style={{ marginBottom: 12 }}
              title="Quyết định không tự trừ điểm uy tín. Muốn trừ điểm, hãy ghi vi phạm ở trang Sinh viên." />
          )}
          <Form.Item name="note" label="Ghi chú cho sinh viên"
            rules={[{ required: true, whitespace: true, min: 10, max: 500, transform: (v?: string) => v?.trim(), message: 'Ghi chú phải dài 10–500 ký tự' }]}>
            <Input.TextArea aria-label="Ghi chú cho sinh viên" rows={4} maxLength={500} showCount />
          </Form.Item>
          {/* No past-day check here: the server goes by its own (demo) clock. */}
          <Form.Item name="leaveBy" label="Phải rời trước hết ngày" rules={[{ required: true, message: 'Chọn hạn rời' }]}
            extra={stay && `Từ hôm nay đến ngày kết thúc kỳ ${dayjs(stay.endDate).format('DD/MM/YYYY')}.`}>
            <DatePicker format="DD/MM/YYYY" />
          </Form.Item>
        </Form>
      </Modal>
      <Modal title="Ra quyết định này?" open={draft !== null} okText="Đồng ý ra quyết định" cancelText="Quay lại sửa" confirmLoading={decide.isPending}
        okButtonProps={{ danger: true }} onOk={send} onCancel={() => { if (!decide.isPending) setDraft(null) }}>
        {draft && stay && (
          <Typography.Paragraph>
            {bookingLabel(stay)} phải trả phòng trước hết ngày {draft.leaveBy.format('DD/MM/YYYY')}. Sinh viên nhận thông báo ngay.
          </Typography.Paragraph>
        )}
        {nextTerms}
        {!!preview.data?.nextTerms.length && <Typography.Text type="secondary">Hủy quyết định sau này không khôi phục đơn kỳ sau.</Typography.Text>}
      </Modal>
    </>
  )
}
