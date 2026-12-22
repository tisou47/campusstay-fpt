import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, DatePicker, Form, Input, InputNumber, Modal, Space, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { json, type Invoice } from '../api/types'
import { formatVnd, moneyInput } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { fmtDate, fmtDateTime } from '../pages/TermsPage'
import { outside } from './LateRequestModal'
import { useBusinessDay } from './StayModals'

/** "I have transferred" under an invoice the student still owes: the button, then what the accountant said. */
export function PaymentReportBox({ invoice }: { invoice: Invoice }) {
  const [open, setOpen] = useState(false)
  const { report: r, canReport } = invoice
  const waiting = r?.status === 'WAITING'
  const rejected = r?.status === 'REJECTED' && invoice.status !== 'PAID'
  if (!waiting && !rejected && !canReport) return null
  return (
    <Space orientation="vertical" style={{ width: '100%' }}>
      {waiting && (
        <Alert type="info" showIcon title="Đang chờ kế toán kiểm tra"
          description={`Bạn báo đã chuyển ${formatVnd(r.amount)} ngày ${fmtDate(r.transferredOn)}.`
            + (invoice.kind === 'REGISTRATION' && invoice.payment && invoice.dueAt ? ` Suất phòng được giữ tới ${fmtDateTime(invoice.dueAt)}.` : '')} />
      )}
      {rejected && (
        <Alert type="warning" showIcon title="Kế toán chưa thấy khoản bạn báo"
          description={`Lý do: ${r.rejectReason}` + (!canReport && invoice.payment ? '. Hãy mang biên lai tới văn phòng KTX.' : '')} />
      )}
      {canReport && <Button onClick={() => setOpen(true)}>Tôi đã chuyển khoản</Button>}
      {canReport && <ReportModal invoice={invoice} open={open} onClose={() => setOpen(false)} />}
    </Space>
  )
}

function ReportModal({ invoice, open, onClose }: { invoice: Invoice; open: boolean; onClose: () => void }) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const today = useBusinessDay()
  useEffect(() => {
    if (open) form.setFieldsValue({ amount: invoice.remaining, transferredOn: today ? dayjs(today) : undefined })
  }, [open, invoice.remaining, today, form])
  const send = useMutation({
    mutationFn: (v: { amount: number; transferredOn: Dayjs; reference?: string }) => api<Invoice>(`/me/invoices/${invoice.id}/payment-report`,
      json('POST', { amount: v.amount, transferredOn: v.transferredOn.format('YYYY-MM-DD'), reference: v.reference?.trim() || null })),
    onSuccess: () => {
      message.success('Đã báo cho kế toán')
      qc.invalidateQueries({ queryKey: ['me'] })
      onClose()
    },
    onError,
  })
  return (
    <Modal title="Báo đã chuyển khoản" open={open} onCancel={onClose} onOk={() => form.submit()} okText="Gửi báo cáo"
      confirmLoading={send.isPending} forceRender>
      <Typography.Paragraph type="secondary">
        Chỉ báo sau khi đã chuyển. Báo cáo này không thay cho việc chuyển tiền: kế toán sẽ kiểm tra với ngân hàng.
      </Typography.Paragraph>
      <Form form={form} name="payment-report" layout="vertical" onFinish={(v) => send.mutate(v)}>
        <Form.Item name="amount" label="Số tiền đã chuyển" rules={[{ required: true, message: 'Nhập số tiền' }]}>
          <InputNumber<number> min={1} max={999_999_999_999} style={{ width: '100%' }} {...moneyInput} addonAfter="₫" />
        </Form.Item>
        <Form.Item name="transferredOn" label="Ngày chuyển" rules={[{ required: true, message: 'Chọn ngày chuyển' }]}>
          <DatePicker format="DD/MM/YYYY" disabledDate={outside(null, today)} />
        </Form.Item>
        <Form.Item name="reference" label="Mã giao dịch ngân hàng (nếu có)" extra="Có trong biên lai của ứng dụng ngân hàng, giúp kế toán tìm nhanh hơn.">
          <Input maxLength={60} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
