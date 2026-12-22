import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, DatePicker, Form, Input, InputNumber, Modal, Popconfirm, Space, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { json, TRANSACTION_RESULT, type PaymentReportRow, type PaymentTransaction } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { outside, REASON_RULES } from '../components/LateRequestModal'
import { useBusinessDay } from '../components/StayModals'
import { DataTable } from '../components/ui/DataTable'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { formatVnd, moneyInput } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { fmtDate, fmtDateTime } from './TermsPage'

/** Thanh toán, "Sinh viên báo đã chuyển": find each transfer, record it, or say it is not there. */
export function PaymentReportsTab({ onInvoice }: { onInvoice: (id: number) => void }) {
  const canMatch = useHasRole('ACCOUNTANT', 'DORM_MANAGER')
  const canRecord = useHasRole('ACCOUNTANT')
  const [recording, setRecording] = useState<PaymentReportRow | null>(null)
  const [rejecting, setRejecting] = useState<PaymentReportRow | null>(null)
  const waiting = useQuery({ queryKey: ['payments', 'reports', 'WAITING'], queryFn: () => api<PaymentReportRow[]>('/admin/payment-reports?status=WAITING') })
  const decided = useQuery({ queryKey: ['payments', 'reports', 'DECIDED'], queryFn: () => api<PaymentReportRow[]>('/admin/payment-reports?status=DECIDED') })
  const match = useSave<PaymentTransaction>((t) => `Đã ghép vào ${t.invoiceCode}: ${TRANSACTION_RESULT[t.result].label}`)
  // Amount, day and code in one cell so the row's buttons fit a 1366px laptop (DESIGN.md 6).
  const columns = [
    { title: 'Hóa đơn', dataIndex: 'invoiceCode', width: 105, render: (c: string, r: PaymentReportRow) => <Button type="link" size="small" style={{ padding: 0 }} onClick={() => onInvoice(r.invoiceId)}>{c}</Button> },
    { title: 'Sinh viên', key: 'student', width: 150, render: (_: unknown, r: PaymentReportRow) => <>{r.studentCode}<br />{r.fullName}</> },
    {
      title: 'Báo đã chuyển', key: 'reported', width: 190,
      render: (_: unknown, r: PaymentReportRow) => (
        <div style={{ overflowWrap: 'anywhere' }}>
          {formatVnd(r.amount)}, {fmtDate(r.transferredOn)}
          {r.reference && <><br />Mã {r.reference}</>}
        </div>
      ),
    },
  ]
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Typography.Title level={5} style={{ margin: 0 }}>Chờ kiểm tra</Typography.Title>
      <QueryState query={waiting} errorText="Không tải được báo cáo chuyển khoản đang chờ.">
        {(data) => (
          <DataTable<PaymentReportRow> rowKey="id" size="small" dataSource={data} pagination={false} scroll={{ x: 1000 }}
            locale={{ emptyText: 'Không có báo cáo nào chờ kiểm tra.' }}
            columns={[...columns,
              { title: 'Giữ chỗ tới', dataIndex: 'holdExpiresAt', width: 105, render: (v: string | null) => (v ? fmtDateTime(v) : '—') },
              {
                title: 'Giao dịch chưa khớp có thể là khoản này', key: 'suggestions',
                render: (_: unknown, r) => (r.suggestions.length === 0 ? 'Chưa thấy' : (
                  <Space orientation="vertical" size={4}>
                    {r.suggestions.map((t) => (
                      <Space key={t.id} align="start">
                        <span style={{ overflowWrap: 'anywhere' }}>{formatVnd(t.amount)}, {fmtDateTime(t.receivedAt)}: “{t.content}”{t.note && <><br /><Typography.Text type="warning">{t.note}</Typography.Text></>}</span>
                        {canMatch && (
                          <Popconfirm title={`Ghép giao dịch này vào ${r.invoiceCode}?`} description={t.note} okText="Ghép" cancelText="Không"
                            onConfirm={() => match.mutateAsync({ path: `/admin/payments/transactions/${t.id}/match`, body: { invoiceId: r.invoiceId } }).catch(() => undefined)}>
                            <Button size="small">Ghép</Button>
                          </Popconfirm>
                        )}
                      </Space>
                    ))}
                  </Space>
                )),
              },
              {
                title: '', key: 'actions', width: 205,
                render: (_: unknown, r) => (
                  <Space>
                    {canRecord && <Button size="small" onClick={() => setRecording(r)}>Ghi giao dịch</Button>}
                    {canMatch && <Button size="small" danger onClick={() => setRejecting(r)}>Từ chối</Button>}
                  </Space>
                ),
              }]} />
        )}
      </QueryState>
      <Typography.Title level={5} style={{ margin: 0 }}>Đã xử lý</Typography.Title>
      <QueryState query={decided} errorText="Không tải được báo cáo chuyển khoản đã xử lý.">
        {(data) => (
          <DataTable<PaymentReportRow> rowKey="id" size="small" dataSource={data} pagination={false}
            locale={{ emptyText: 'Chưa có báo cáo nào được xử lý.' }}
            columns={[...columns, {
              title: 'Kết quả', key: 'result',
              render: (_: unknown, r) => (r.status === 'RECEIVED'
                ? <StatusTag tone="success">Đã nhận tiền</StatusTag>
                : <span><StatusTag tone="error">Từ chối</StatusTag> {r.rejectReason}</span>),
            }]} />
        )}
      </QueryState>
      {canRecord && <RecordModal report={recording} onClose={() => setRecording(null)} />}
      {canMatch && <RejectModal report={rejecting} onClose={() => setRejecting(null)} />}
    </Space>
  )
}

function useSave<T>(done: (result: T) => string, onClose?: () => void) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  return useMutation({
    mutationFn: ({ path, body }: { path: string; body: object }) => api<T>(path, json('POST', body)),
    onSuccess: (result) => {
      message.success(done(result))
      onClose?.()
    },
    onError,
    // Also after a refusal: the money may have arrived while the form was open.
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ['payments'] })
      qc.invalidateQueries({ queryKey: ['dashboard'] })
    },
  })
}

function RecordModal({ report, onClose }: { report: PaymentReportRow | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const today = useBusinessDay()
  const save = useSave<PaymentTransaction>((t) => `Đã ghi vào ${t.invoiceCode}: ${TRANSACTION_RESULT[t.result].label}`, onClose)
  useEffect(() => {
    if (report) form.setFieldsValue({ reference: report.reference ?? '', amount: report.amount, receivedOn: dayjs(report.transferredOn) })
  }, [report, form])
  return (
    <Modal title={`Ghi giao dịch cho ${report?.invoiceCode ?? ''}`} open={report !== null} onCancel={onClose} onOk={() => form.submit()}
      confirmLoading={save.isPending} okText="Ghi giao dịch" forceRender>
      <Typography.Paragraph type="secondary">
        Chỉ ghi khoản bạn thấy trên sao kê ngân hàng mà hệ thống chưa có. Nhập theo sao kê, không theo lời báo của sinh viên.
      </Typography.Paragraph>
      <Form form={form} name="payment-record" layout="vertical"
        onFinish={(v: { reference: string; amount: number; receivedOn: Dayjs }) => save.mutate({
          path: `/admin/payment-reports/${report!.id}/record`,
          body: { reference: v.reference.trim(), amount: v.amount, receivedOn: v.receivedOn.format('YYYY-MM-DD') },
        })}>
        <Form.Item name="reference" label="Mã giao dịch trên sao kê" rules={[{ required: true, whitespace: true, message: 'Nhập mã giao dịch' }]}>
          <Input maxLength={60} />
        </Form.Item>
        <Form.Item name="amount" label="Số tiền" rules={[{ required: true, message: 'Nhập số tiền' }]}>
          <InputNumber<number> min={1} max={999_999_999_999} style={{ width: '100%' }} {...moneyInput} addonAfter="₫" />
        </Form.Item>
        <Form.Item name="receivedOn" label="Ngày nhận" rules={[{ required: true, message: 'Chọn ngày nhận' }]}>
          <DatePicker format="DD/MM/YYYY" disabledDate={outside(null, today)} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function RejectModal({ report, onClose }: { report: PaymentReportRow | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const save = useSave<void>(() => 'Đã từ chối báo cáo', onClose)
  useEffect(() => {
    if (report) form.resetFields()
  }, [report, form])
  return (
    <Modal title={`Từ chối báo cáo của ${report?.fullName ?? ''}`} open={report !== null} onCancel={onClose} onOk={() => form.submit()}
      confirmLoading={save.isPending} okText="Từ chối" okButtonProps={{ danger: true }} forceRender>
      <Typography.Paragraph type="secondary">Sinh viên nhận được lý do này. Nếu lần báo này đã kéo dài hạn giữ suất thì hạn về như cũ, còn ít nhất 2 giờ.</Typography.Paragraph>
      <Form form={form} name="payment-reject" layout="vertical"
        onFinish={(v: { reason: string }) => save.mutate({ path: `/admin/payment-reports/${report!.id}/reject`, body: { reason: v.reason.trim() } })}>
        <Form.Item name="reason" label="Lý do từ chối" rules={REASON_RULES}>
          <Input.TextArea rows={4} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
