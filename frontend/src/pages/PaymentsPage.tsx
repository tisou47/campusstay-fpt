import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Checkbox, DatePicker, Drawer, Form, Input, InputNumber, Modal, Select, Space, Tabs, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api, download } from '../api/client'
import {
  INVOICE_STATUS,
  invoiceStatusLabel,
  REFUND_KIND,
  TRANSACTION_RESULT,
  json,
  type ClockInfo,
  type Invoice,
  type PageResult,
  type PaymentTransaction,
  type RefundQueueItem,
  type Term,
} from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { InvoiceDetail, InvoiceStatusTag } from '../components/InvoiceDetail'
import { businessDay, formatVnd, moneyInput } from '../lib/format'
import { canWriteOff } from '../lib/invoice'
import { useApiError } from '../lib/useApiError'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag, type Tone } from '../components/ui/StatusTag'
import { PaymentReportsTab } from './PaymentReportsTab'
import { fmtDateTime } from './TermsPage'

const RESULT_TONE: Record<PaymentTransaction['result'], Tone> = { MATCHED: 'success', UNDERPAID: 'warning', OVERPAID: 'info', LATE: 'warning', UNMATCHED: 'error' }
const resultOptions = Object.entries(TRANSACTION_RESULT).map(([value, r]) => ({ value, label: r.label }))
const invoiceStatusOptions = Object.entries(INVOICE_STATUS).map(([value, s]) => ({ value, label: s.label }))

/** The accountant's screen: incoming transfers, refunds to make, invoices. Other staff only read. */
export function PaymentsPage() {
  const [invoiceId, setInvoiceId] = useState<number | null>(null)
  const [params] = useSearchParams()
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <PageHeader title="Thanh toán" />
      <Tabs
        defaultActiveKey={params.get('tab') ?? 'tx'}
        items={[
          { key: 'tx', label: 'Giao dịch', children: <TransactionsTab onInvoice={setInvoiceId} /> },
          { key: 'reports', label: 'Sinh viên báo đã chuyển', children: <PaymentReportsTab onInvoice={setInvoiceId} /> },
          { key: 'refund', label: 'Cần hoàn', children: <RefundQueueTab /> },
          { key: 'invoices', label: 'Hóa đơn', children: <InvoicesTab onInvoice={setInvoiceId} /> },
        ]}
      />
      <InvoiceDrawer id={invoiceId} onClose={() => setInvoiceId(null)} />
    </Space>
  )
}

function TransactionsTab({ onInvoice }: { onInvoice: (id: number) => void }) {
  const canEdit = useHasRole('ACCOUNTANT', 'DORM_MANAGER')
  const [filters, setFilters] = useState<Record<string, string | undefined>>({})
  const [page, setPage] = useState(0)
  const [matching, setMatching] = useState<PaymentTransaction | null>(null)
  const [refunding, setRefunding] = useState<PaymentTransaction | null>(null)
  const set = (patch: Record<string, string | undefined>) => {
    setFilters({ ...filters, ...patch })
    setPage(0)
  }
  const params = new URLSearchParams({ page: String(page), size: '50' })
  Object.entries(filters).forEach(([k, v]) => v && params.set(k, v))
  const { data, isLoading } = useQuery({
    queryKey: ['payments', 'transactions', params.toString()],
    queryFn: () => api<PageResult<PaymentTransaction>>(`/admin/payments/transactions?${params}`),
  })

  return (
    <>
      <Space wrap style={{ marginBottom: 16 }}>
          <Input.Search allowClear placeholder="Nội dung, mã giao dịch, mã hóa đơn, MSSV" aria-label="Tìm giao dịch" style={{ width: 330 }} onSearch={(v) => set({ q: v })} />
          <Select allowClear placeholder="Kết quả" style={{ width: 160 }} options={resultOptions} onChange={(v) => set({ result: v })} />
          <DatePicker.RangePicker
            format="DD/MM/YYYY"
            onChange={(r) => set({ from: r?.[0]?.format('YYYY-MM-DD'), to: r?.[1]?.format('YYYY-MM-DD') })}
          />
          <InputNumber<number> placeholder="Từ số tiền" style={{ width: 150 }} {...moneyInput} onChange={(v) => set({ minAmount: v ? String(v) : undefined })} />
          <InputNumber<number> placeholder="Đến số tiền" style={{ width: 150 }} {...moneyInput} onChange={(v) => set({ maxAmount: v ? String(v) : undefined })} />
        </Space>
      <DataTable<PaymentTransaction>
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={data?.items}
        pagination={{ current: page + 1, pageSize: 50, total: data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        columns={[
          { title: 'Thời gian', dataIndex: 'receivedAt', width: 140, render: fmtDateTime },
          { title: 'Nguồn', dataIndex: 'gateway', width: 90, ellipsis: true },
          { title: 'Số tiền', dataIndex: 'amount', align: 'right', width: 120, render: formatVnd },
          { title: 'Nội dung', dataIndex: 'content', ellipsis: true },
          {
            title: 'Kết quả',
            dataIndex: 'result',
            render: (r: PaymentTransaction['result'], t) => (
              <span title={t.note ?? undefined}><StatusTag tone={RESULT_TONE[r]}>{TRANSACTION_RESULT[r].label}</StatusTag></span>
            ),
          },
          {
            title: 'Hóa đơn',
            dataIndex: 'invoiceCode',
            render: (c: string | null, t) => (c ? <Button type="link" size="small" style={{ padding: 0 }} onClick={() => onInvoice(t.invoiceId!)}>{c}</Button> : '—'),
          },
          { title: 'Sinh viên', dataIndex: 'studentCode', ellipsis: true, render: (c: string | null, t) => (c ? `${c} — ${t.fullName}` : '—') },
          {
            title: 'Cần hoàn',
            dataIndex: 'refundDue',
            align: 'right',
            render: (v: number, t) => (v > 0 ? `${formatVnd(v)}${t.refundedAmount >= v ? ' (đã hoàn)' : ''}` : '—'),
          },
          ...(canEdit
            ? [{
                title: '',
                key: 'actions',
                render: (_: unknown, t: PaymentTransaction) => (
                  <Space>
                    {t.result === 'UNMATCHED' && <Button size="small" onClick={() => setMatching(t)}>Ghép</Button>}
                    {t.refundDue > t.refundedAmount && <Button size="small" onClick={() => setRefunding(t)}>Đã hoàn</Button>}
                  </Space>
                ),
              }]
            : []),
        ]}
      />
      <MatchModal tx={matching} onClose={() => setMatching(null)} />
      <RefundModal target={refunding && { path: `/admin/payments/transactions/${refunding.id}/refund`, amount: refunding.refundDue - refunding.refundedAmount }} onClose={() => setRefunding(null)} />
    </>
  )
}

function MatchModal({ tx, onClose }: { tx: PaymentTransaction | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [q, setQ] = useState('')
  const [invoiceId, setInvoiceId] = useState<number | null>(null)
  const { data: found, isFetching } = useQuery({
    queryKey: ['payments', 'invoice-search', q],
    queryFn: () => api<PageResult<Invoice>>(`/admin/invoices?size=20&q=${encodeURIComponent(q)}`),
    enabled: tx !== null && q.trim().length >= 2,
  })
  const close = () => {
    setQ('')
    setInvoiceId(null)
    onClose()
  }
  const match = useMutation({
    mutationFn: () => api<PaymentTransaction>(`/admin/payments/transactions/${tx!.id}/match`, json('POST', { invoiceId })),
    onSuccess: (t) => {
      message.success(`Đã ghép vào ${t.invoiceCode}: ${TRANSACTION_RESULT[t.result].label}`)
      qc.invalidateQueries({ queryKey: ['payments'] })
      close()
    },
    onError,
  })
  return (
    <Modal
      title="Ghép giao dịch vào hóa đơn"
      open={tx !== null}
      onCancel={close}
      onOk={() => match.mutate()}
      okText="Ghép"
      okButtonProps={{ disabled: invoiceId === null }}
      confirmLoading={match.isPending}
      destroyOnHidden
    >
      {tx && (
        <Typography.Paragraph>
          {formatVnd(tx.amount)} lúc {fmtDateTime(tx.receivedAt)} — nội dung “{tx.content}”
        </Typography.Paragraph>
      )}
      <Select
        showSearch={{ filterOption: false, onSearch: setQ }}
        style={{ width: '100%' }}
        placeholder="Tìm hóa đơn theo mã, MSSV hoặc họ tên"
        loading={isFetching}
        value={invoiceId}
        onChange={setInvoiceId}
        notFoundContent={q.trim().length < 2 ? 'Nhập ít nhất 2 ký tự' : 'Không có hóa đơn'}
        options={(found?.items ?? []).map((i) => ({
          value: i.id,
          label: `${i.code} — ${i.studentCode} ${i.fullName} — kỳ ${i.termName} — còn ${formatVnd(i.remaining)} (${invoiceStatusLabel(i.status, i.paidAmount)})`,
        }))}
      />
    </Modal>
  )
}

/** Records a refund made outside the system: a transaction's refund_due or a row of the refunds table. */
function RefundModal({ target, onClose }: { target: { path: string; amount: number } | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [form] = Form.useForm<{ refundedOn: Dayjs; reference: string; note?: string }>()
  // Default "Ngày hoàn" = today in business time (demo clock), slice 9 §6 item 1.
  const clock = useQuery({ queryKey: ['clock'], queryFn: () => api<ClockInfo>('/clock') })
  const refund = useMutation({
    mutationFn: (v: { refundedOn: Dayjs; reference: string; note?: string }) =>
      api(target!.path, json('POST', {
        refundedOn: v.refundedOn.format('YYYY-MM-DD'),
        reference: v.reference,
        note: v.note,
      })),
    onSuccess: () => {
      message.success('Đã ghi nhận hoàn tiền')
      qc.invalidateQueries({ queryKey: ['payments'] })
      onClose()
    },
    onError,
  })
  return (
    <Modal
      title={target ? `Ghi nhận đã hoàn ${formatVnd(target.amount)}` : ''}
      open={target !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Lưu"
      confirmLoading={refund.isPending}
      destroyOnHidden
    >
      <Typography.Paragraph type="secondary">Hệ thống không chuyển tiền: hãy chuyển khoản hoàn cho sinh viên trước, rồi ghi lại ở đây.</Typography.Paragraph>
      <Form form={form} layout="vertical" initialValues={{ refundedOn: dayjs(clock.data ? businessDay(clock.data) : undefined) }} onFinish={(v) => refund.mutate(v)} preserve={false}>
        <Form.Item name="refundedOn" label="Ngày hoàn" rules={[{ required: true, message: 'Chọn ngày hoàn' }]}>
          <DatePicker format="DD/MM/YYYY" />
        </Form.Item>
        <Form.Item name="reference" label="Mã tham chiếu chuyển khoản hoàn" rules={[{ required: true, whitespace: true, message: 'Cần nhập mã tham chiếu' }]}>
          <Input maxLength={100} />
        </Form.Item>
        <Form.Item name="note" label="Ghi chú">
          <Input.TextArea rows={2} maxLength={500} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function InvoicesTab({ onInvoice }: { onInvoice: (id: number) => void }) {
  const [filters, setFilters] = useState<Record<string, string | undefined>>({})
  const [page, setPage] = useState(0)
  const set = (patch: Record<string, string | undefined>) => {
    setFilters({ ...filters, ...patch })
    setPage(0)
  }
  const params = new URLSearchParams({ page: String(page), size: '50' })
  Object.entries(filters).forEach(([k, v]) => v && params.set(k, v))
  const { data, isLoading } = useQuery({
    queryKey: ['payments', 'invoices', params.toString()],
    queryFn: () => api<PageResult<Invoice>>(`/admin/invoices?${params}`),
  })
  const { data: terms } = useQuery({ queryKey: ['terms'], queryFn: () => api<Term[]>('/admin/terms') })
  return (
    <>
      <Space wrap style={{ marginBottom: 16 }}>
        <Input.Search allowClear placeholder="Mã hóa đơn, MSSV, họ tên" aria-label="Tìm hóa đơn" style={{ width: 260 }} onSearch={(v) => set({ q: v })} />
        <Select allowClear placeholder="Kỳ" aria-label="Kỳ" style={{ width: 160 }} options={(terms ?? []).map((t) => ({ value: String(t.id), label: t.name }))} onChange={(v) => set({ termId: v })} />
        <Select allowClear placeholder="Trạng thái" aria-label="Trạng thái hóa đơn" style={{ width: 180 }} options={invoiceStatusOptions} onChange={(v) => set({ status: v })} />
      </Space>
      <DataTable<Invoice>
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={data?.items}
        onRow={(i) => ({ onClick: () => onInvoice(i.id), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: 50, total: data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        columns={[
          // The code is a button, so a keyboard opens the invoice too.
          { title: 'Mã', dataIndex: 'code', render: (c: string, i: Invoice) => <Button type="link" size="small" style={{ padding: 0 }} onClick={(e) => { e.stopPropagation(); onInvoice(i.id) }}>{c}</Button> },
          { title: 'Sinh viên', dataIndex: 'studentCode', ellipsis: true, render: (c: string, i: Invoice) => `${c} — ${i.fullName}` },
          { title: 'Kỳ', dataIndex: 'termName', width: 110 },
          { title: 'Tổng', dataIndex: 'amount', align: 'right', render: formatVnd },
          { title: 'Đã trả', dataIndex: 'paidAmount', align: 'right', render: formatVnd },
          { title: 'Trạng thái', dataIndex: 'status', render: (s: Invoice['status'], i: Invoice) => <InvoiceStatusTag status={s} paidAmount={i.paidAmount} /> },
          { title: 'Hạn trả', dataIndex: 'dueAt', render: fmtDateTime },
        ]}
      />
    </>
  )
}

function InvoiceDrawer({ id, onClose }: { id: number | null; onClose: () => void }) {
  const { data } = useQuery({
    queryKey: ['payments', 'invoice', id],
    queryFn: () => api<Invoice>(`/admin/invoices/${id}`),
    enabled: id !== null,
  })
  const invoice = id !== null && data?.id === id ? data : null
  const canEdit = useHasRole('ACCOUNTANT', 'SUPER_ADMIN')
  const [writingOff, setWritingOff] = useState(false)
  return (
    <Drawer title={invoice ? `Hóa đơn ${invoice.code} — ${invoice.fullName} (${invoice.studentCode})` : 'Hóa đơn'} open={id !== null} onClose={onClose} size={640}>
      {invoice && (
        <Space orientation="vertical" style={{ width: '100%' }}>
          <Space wrap>
            <InvoiceStatusTag status={invoice.status} paidAmount={invoice.paidAmount} />
            <span>Kỳ {invoice.termName}</span>
            <span>Hạn trả {fmtDateTime(invoice.dueAt)}</span>
            {canEdit && canWriteOff(invoice) && <Button danger onClick={() => setWritingOff(true)}>Xóa nợ</Button>}
          </Space>
          <InvoiceDetail invoice={invoice} showTransactions viewer="staff" />
          <WriteOffModal invoice={writingOff ? invoice : null} onClose={() => setWritingOff(false)} />
        </Space>
      )}
    </Drawer>
  )
}

/** Lát 23 (BR-BT-06): nothing paid → cancelled; part paid → cut to what was paid, nothing goes back. */
function WriteOffModal({ invoice, onClose }: { invoice: Invoice | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [form] = Form.useForm<{ reason: string }>()
  const writeOff = useMutation({
    mutationFn: (v: { reason: string }) => api(`/admin/invoices/${invoice!.id}/write-off`, json('POST', v)),
    onSuccess: () => {
      message.success('Đã xóa nợ')
      qc.invalidateQueries({ queryKey: ['payments'] })
      onClose()
    },
    onError,
  })
  return (
    <Modal
      title={invoice ? `Xóa nợ ${formatVnd(invoice.amount - invoice.paidAmount)}` : ''}
      open={invoice !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Xóa nợ"
      okButtonProps={{ danger: true }}
      confirmLoading={writeOff.isPending}
      destroyOnHidden
    >
      <Typography.Paragraph type="secondary">
        {invoice && invoice.paidAmount > 0
          ? `Hóa đơn giảm còn ${formatVnd(invoice.paidAmount)} đã trả và thành đã thanh toán. Không hoàn phần đã trả.`
          : 'Hóa đơn chưa trả đồng nào sẽ bị hủy.'}
      </Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={(v) => writeOff.mutate(v)} preserve={false}>
        <Form.Item name="reason" label="Lý do" rules={[{ required: true, whitespace: true, min: 20, message: 'Lý do cần ít nhất 20 ký tự' }]}>
          <Input.TextArea rows={3} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}

/** "Cần hoàn": transfers to send back (slice 4) and refunds from check-out, no-show, transfers (slice 7), one list. */
function RefundQueueTab() {
  const canEdit = useHasRole('ACCOUNTANT', 'DORM_MANAGER')
  const accountant = useHasRole('ACCOUNTANT')
  const [refunding, setRefunding] = useState<RefundQueueItem | null>(null)
  const [bouncing, setBouncing] = useState<RefundQueueItem | null>(null)
  const [missingOnly, setMissingOnly] = useState(false)
  const queue = useQuery({
    queryKey: ['payments', 'refund-queue', missingOnly],
    queryFn: () => api<RefundQueueItem[]>(`/admin/refund-queue${missingOnly ? '?missingAccount=true' : ''}`),
  })
  return (
    <>
      <Space style={{ marginBottom: 12 }}>
        <Checkbox checked={missingOnly} onChange={(e) => setMissingOnly(e.target.checked)}>Chỉ khoản thiếu số tài khoản</Checkbox>
        {accountant && <Button onClick={() => download('/admin/refund-queue.csv', 'can-hoan.csv')}>Xuất CSV</Button>}
      </Space>
      <QueryState query={queue} errorText="Không tải được hàng chờ hoàn tiền.">
        {(data) => (
      <DataTable<RefundQueueItem>
        rowKey={(r) => `${r.source}-${r.id}`}
        size="small"
        dataSource={data}
        locale={{ emptyText: missingOnly ? 'Không khoản nào thiếu số tài khoản.' : 'Không có khoản nào chờ hoàn.' }}
        pagination={{ pageSize: 50, showSizeChanger: false }}
        columns={[
          { title: 'Ngày', dataIndex: 'createdAt', width: 140, render: fmtDateTime },
          { title: 'Sinh viên', dataIndex: 'studentCode', ellipsis: true, render: (c: string | null, r) => (c ? `${c} — ${r.fullName}` : '—') },
          { title: 'Loại', dataIndex: 'kind', width: 120, ellipsis: true, render: (k: string) => REFUND_KIND[k] ?? k },
          {
            // Dòng 64: amount is what is still owed; a partly refunded transfer also shows what went out of what was due.
            title: 'Còn phải hoàn', dataIndex: 'amount', align: 'right', width: 160,
            render: (v: number, r: RefundQueueItem) => (
              <>
                {formatVnd(v)}
                {r.refundedAmount > 0 && (
                  <Typography.Text type="secondary" style={{ display: 'block', fontSize: 13 }}>
                    Đã hoàn {formatVnd(r.refundedAmount)} / {formatVnd(r.refundDue)}
                  </Typography.Text>
                )}
              </>
            ),
          },
          {
            title: 'Tài khoản nhận', key: 'account', ellipsis: true,
            // Spec 6.1: the API already masks the number for every role but the accountant.
            render: (_: unknown, r: RefundQueueItem) => (r.missingAccount
              ? <StatusTag tone="error">Thiếu số tài khoản</StatusTag>
              : `${r.bankBin} · ${r.accountNo} · ${r.holderName}`),
          },
          { title: 'Lý do', dataIndex: 'reason', ellipsis: true },
          ...(canEdit
            ? [{
                title: '', key: 'actions', render: (_: unknown, r: RefundQueueItem) => (
                  <Space>
                    <Button size="small" onClick={() => setRefunding(r)}>Đã hoàn</Button>
                    {r.exported && <Button size="small" danger onClick={() => setBouncing(r)}>Ngân hàng trả lại</Button>}
                  </Space>
                ),
              }]
            : []),
        ]}
      />
        )}
      </QueryState>
      <RefundModal
        target={refunding && {
          path: refunding.source === 'TRANSACTION' ? `/admin/payments/transactions/${refunding.id}/refund` : `/admin/refunds/${refunding.id}/refund`,
          amount: refunding.amount,
        }}
        onClose={() => setRefunding(null)}
      />
      <BounceModal item={bouncing} onClose={() => setBouncing(null)} />
    </>
  )
}

/** Lát 26 dòng 82: the bank returned an exported refund; the line goes back to the queue and the student's account opens. */
function BounceModal({ item, onClose }: { item: RefundQueueItem | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [form] = Form.useForm<{ reason: string }>()
  const bounce = useMutation({
    mutationFn: (v: { reason: string }) => api(`/admin/refunds/${item!.id}/bounce`, json('POST', { reason: v.reason })),
    onSuccess: () => {
      message.success('Đã ghi ngân hàng trả lại. Sinh viên được báo để kiểm tra số tài khoản')
      qc.invalidateQueries({ queryKey: ['payments'] })
      onClose()
    },
    onError,
  })
  return (
    <Modal
      title={item ? `Ngân hàng trả lại khoản hoàn ${formatVnd(item.amount)}` : ''}
      open={item !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Ghi nhận"
      confirmLoading={bounce.isPending}
      destroyOnHidden
    >
      <Typography.Paragraph type="secondary">Khoản này quay lại danh sách cần hoàn và sẽ có trong file CSV lần sau.</Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={(v) => bounce.mutate(v)} preserve={false}>
        <Form.Item name="reason" label="Lý do ngân hàng trả lại"
          rules={[{ required: true, whitespace: true, message: 'Cần nhập lý do' },
            { validator: (_, v?: string) => ((v ?? '').trim().length >= 10 ? Promise.resolve() : Promise.reject(new Error('Lý do cần ít nhất 10 ký tự'))) }]}>
          <Input.TextArea rows={2} maxLength={500} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
