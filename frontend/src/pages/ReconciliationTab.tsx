import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, DatePicker, Form, Input, Modal, Space, Typography, Upload } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useState } from 'react'
import { api, ApiErrorResponse, download } from '../api/client'
import {
  json,
  type ReconciliationDetail,
  type ReconciliationItem,
  type ReconciliationKind,
  type ReconciliationRun,
  type ReconciliationStatus,
} from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { InvoiceSearchSelect } from '../components/InvoiceSearchSelect'
import { useBusinessDay } from '../components/StayModals'
import { DataTable } from '../components/ui/DataTable'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag, type Tone } from '../components/ui/StatusTag'
import { formatVnd } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { fmtDateTime } from './TermsPage'

const KIND: Record<ReconciliationKind, { label: string; tone: Tone }> = {
  MISSING: { label: 'Thiếu trong hệ thống', tone: 'error' },
  NOT_IN_BANK: { label: 'Không có ở ngân hàng', tone: 'warning' },
  AMOUNT_DIFFERS: { label: 'Lệch tiền', tone: 'warning' },
}
const STATUS: Record<Exclude<ReconciliationStatus, 'OPEN'>, { label: string; tone: Tone }> = {
  RECORDED: { label: 'Đã ghi vào hóa đơn', tone: 'success' },
  CLOSED: { label: 'Đã đóng', tone: 'neutral' },
  REPLACED: { label: 'Đã thay bằng lần sau', tone: 'neutral' },
}
const MAX_DAYS = 366
const RUNS = ['payments', 'reconciliations']

// Codes, contents and emails break anywhere, so the columns share the width instead of cutting the text.
const wrap = () => ({ style: { overflowWrap: 'anywhere' as const, minWidth: 90 } })
const vnDay = (d: string | null) => (d ? dayjs(d).format('DD/MM/YYYY') : '—')

/** A day the range picker refuses: after today, or making the range longer than 366 days with the other end. */
export function dayDisabled(d: Dayjs, other: Dayjs | null, today: Dayjs): boolean {
  return d.isAfter(today, 'day') || (other !== null && Math.abs(d.startOf('day').diff(other.startOf('day'), 'day')) >= MAX_DAYS)
}

/** Payments → "Đối soát": a bank statement against the transfers recorded here (spec doi-soat-ngan-hang §5). */
export function ReconciliationTab() {
  const [chosen, setChosen] = useState<number | null>(null)
  const runs = useQuery({ queryKey: RUNS, queryFn: () => api<ReconciliationRun[]>('/admin/reconciliations') })
  const id = chosen ?? runs.data?.[0]?.id ?? null
  const detail = useQuery({
    queryKey: [...RUNS, id],
    queryFn: () => api<ReconciliationDetail>(`/admin/reconciliations/${id}`),
    enabled: id !== null,
  })
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <UploadBox onDone={setChosen} />
      {id !== null && (
        <QueryState query={detail} errorText="Không tải được lần đối soát.">
          {(d) => <RunView detail={d} />}
        </QueryState>
      )}
      <QueryState query={runs} errorText="Không tải được các lần đối soát.">
        {(list) => (
          <>
            <Typography.Title level={5} style={{ margin: 0 }}>Các lần đối soát</Typography.Title>
            <DataTable<ReconciliationRun>
              rowKey="id"
              size="small"
              dataSource={list}
              locale={{ emptyText: 'Chưa đối soát lần nào.' }}
              pagination={{ pageSize: 10, showSizeChanger: false }}
              rowClassName={(r) => (r.id === id ? 'ant-table-row-selected' : '')}
              onRow={(r) => ({ onClick: () => setChosen(r.id), style: { cursor: 'pointer' } })}
              columns={[
                {
                  title: 'Khoảng ngày', key: 'range',
                  // A button, so the keyboard opens a run too.
                  render: (_: unknown, r) => (
                    <Button type="link" size="small" style={{ padding: 0 }} onClick={(e) => { e.stopPropagation(); setChosen(r.id) }}>
                      {vnDay(r.fromDay)} – {vnDay(r.toDay)}
                    </Button>
                  ),
                },
                { title: 'Tệp', dataIndex: 'fileName', ellipsis: true },
                { title: 'Người làm', dataIndex: 'createdBy', ellipsis: true },
                { title: 'Lúc', dataIndex: 'createdAt', width: 140, render: fmtDateTime },
                { title: 'Còn mở', dataIndex: 'open', align: 'right', width: 90 },
              ]}
            />
          </>
        )}
      </QueryState>
    </Space>
  )
}

function UploadBox({ onDone }: { onDone: (id: number) => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const todayText = useBusinessDay()
  const today = todayText ? dayjs(todayText) : null
  const [from, setFrom] = useState<Dayjs | null>(null)
  const [to, setTo] = useState<Dayjs | null>(null)
  const [file, setFile] = useState<File | null>(null)
  // Default: this month up to today, once the server's day is known.
  const start = from ?? today?.startOf('month') ?? null
  const end = to ?? today
  const compare = useMutation({
    mutationFn: () => {
      const body = new FormData()
      body.append('file', file!)
      body.append('from', start!.format('YYYY-MM-DD'))
      body.append('to', end!.format('YYYY-MM-DD'))
      return api<ReconciliationDetail>('/admin/reconciliations', { method: 'POST', body })
    },
    onSuccess: (d) => {
      message.success(`Đã đối soát ${d.run.fileName}`)
      setFile(null)
      qc.invalidateQueries({ queryKey: ['payments'] })
      qc.invalidateQueries({ queryKey: ['dashboard'] })
      onDone(d.run.id)
    },
    onError: (e) => {
      if (!(e instanceof ApiErrorResponse && e.status === 422)) onError(e)
    },
  })
  const refused = compare.error instanceof ApiErrorResponse && compare.error.status === 422 ? compare.error.message : null
  return (
    <Space orientation="vertical" style={{ width: '100%' }}>
      <Space wrap>
        <DatePicker
          aria-label="Từ ngày" placeholder="Từ ngày" format="DD/MM/YYYY" value={start} allowClear={false}
          disabledDate={(d) => !today || dayDisabled(d, end, today) || (end !== null && d.isAfter(end, 'day'))}
          onChange={setFrom}
        />
        <DatePicker
          aria-label="Đến ngày" placeholder="Đến ngày" format="DD/MM/YYYY" value={end} allowClear={false}
          disabledDate={(d) => !today || dayDisabled(d, start, today) || (start !== null && d.isBefore(start, 'day'))}
          onChange={setTo}
        />
        <Upload accept=".xlsx,.xls,.csv" maxCount={1} showUploadList={false} beforeUpload={(f) => { setFile(f); compare.reset(); return false }}>
          <Button>{file ? 'Chọn tệp khác' : 'Chọn tệp sao kê'}</Button>
        </Upload>
        {file && <span style={{ overflowWrap: 'anywhere' }}>{file.name}</span>}
        <Button type="primary" disabled={!file || !start || !end} loading={compare.isPending} onClick={() => compare.mutate()}>
          Đối soát
        </Button>
        <Button type="link" onClick={() => download('/admin/reconciliations/template', 'mau-sao-ke.xlsx').catch(onError)}>
          Tải tệp mẫu
        </Button>
      </Space>
      {refused && <Alert type="error" showIcon title={refused} />}
    </Space>
  )
}

function RunView({ detail: { run, items } }: { detail: ReconciliationDetail }) {
  const accountant = useHasRole('ACCOUNTANT')
  const [recording, setRecording] = useState<ReconciliationItem | null>(null)
  const [closing, setClosing] = useState<ReconciliationItem | null>(null)
  // A day with no money in is normal, so a short file only may explain a "not in the bank" line (plan decision 3).
  const partial = run.firstDay === null || run.firstDay > run.fromDay || (run.lastDay !== null && run.lastDay < run.toDay)
  return (
    <Space orientation="vertical" style={{ width: '100%' }}>
      <Typography.Text type="secondary">
        {vnDay(run.fromDay)} – {vnDay(run.toDay)} · {run.fileName} · {run.createdBy}, {fmtDateTime(run.createdAt)}
      </Typography.Text>
      <Typography.Text strong>
        Khớp {run.matched} · Thiếu trong hệ thống {run.missing} · Không có ở ngân hàng {run.notInBank} · Lệch tiền {run.amountDiffers}
      </Typography.Text>
      <Typography.Text type="secondary">
        Bỏ qua: {run.outgoing} dòng tiền ra, {run.outside} dòng ngoài khoảng ngày
      </Typography.Text>
      {partial && (
        <Alert
          type="warning"
          showIcon
          title={run.firstDay === null
            ? 'Tệp không có khoản tiền vào nào.'
            : `Tệp chỉ có tiền vào từ ${vnDay(run.firstDay)} đến ${vnDay(run.lastDay)}, chưa phủ hết khoảng đã chọn.`}
          description="Nếu tệp thiếu ngày, nhóm “Không có ở ngân hàng” có thể báo nhầm. Nếu những ngày đó chỉ là không có ai chuyển tiền thì không sao."
        />
      )}
      {run.ownMatched > 0 && (
        <Alert
          type="warning"
          showIcon
          title={`${run.ownMatched} khoản khớp do chính ${run.createdBy} ghi tay.`}
          description="Người ghi tay không nên tự kiểm tra khoản của mình. Hãy nhờ người khác tải sao kê từ ngân hàng và đối soát lại khoảng ngày này."
        />
      )}
      <DataTable<ReconciliationItem>
        rowKey="id"
        size="small"
        dataSource={items}
        locale={{ emptyText: 'Không có chỗ lệch nào.' }}
        pagination={{ pageSize: 50, showSizeChanger: false }}
        columns={[
          { title: 'Nhóm', dataIndex: 'kind', width: 150, render: (k: ReconciliationKind) => <StatusTag tone={KIND[k].tone}>{KIND[k].label}</StatusTag> },
          { title: 'Ngày', dataIndex: 'day', width: 100, render: vnDay },
          { title: 'Mã GD', key: 'ref', onCell: wrap, render: (_: unknown, i) => i.bankReference ?? i.transaction?.gatewayTxId ?? '—' },
          { title: 'Ngân hàng', dataIndex: 'bankAmount', align: 'right', width: 120, render: (v: number | null) => (v === null ? '—' : formatVnd(v)) },
          { title: 'Hệ thống', key: 'system', align: 'right', width: 120, render: (_: unknown, i) => (i.transaction ? formatVnd(i.transaction.amount) : '—') },
          { title: 'Nội dung', key: 'content', onCell: () => ({ style: { overflowWrap: 'break-word' as const, minWidth: 160 } }), render: (_: unknown, i) => i.bankContent ?? i.transaction?.content ?? '—' },
          {
            title: 'Hóa đơn, sinh viên', key: 'invoice', onCell: wrap,
            render: (_: unknown, i) => {
              const t = i.transaction
              if (t?.invoiceCode) return `${t.invoiceCode}${t.studentCode ? ` — ${t.studentCode} ${t.fullName}` : ''}`
              return i.suggestedInvoiceCode ? `${i.suggestedInvoiceCode} (theo nội dung)` : '—'
            },
          },
          { title: 'Người ghi tay', dataIndex: 'recordedBy', onCell: wrap, render: (v: string | null) => v ?? '—' },
          {
            title: 'Xử lý', key: 'actions', width: 230,
            render: (_: unknown, i) => (i.status === 'OPEN'
              ? (
                <Space wrap size="small">
                  {accountant && i.kind === 'MISSING' && i.bankReference && <Button size="small" onClick={() => setRecording(i)}>Ghi vào hóa đơn</Button>}
                  <Button size="small" disabled={i.own} onClick={() => setClosing(i)}>Đóng</Button>
                  {i.own && <Typography.Text type="secondary" style={{ fontSize: 13 }}>Bạn đã ghi tay khoản này, người khác phải kiểm tra và đóng</Typography.Text>}
                </Space>
              )
              : (
                <Space orientation="vertical" size={0}>
                  <StatusTag tone={STATUS[i.status].tone}>{STATUS[i.status].label}</StatusTag>
                  {i.note && <Typography.Text style={{ fontSize: 13 }}>{i.note}</Typography.Text>}
                  {i.decidedBy && <Typography.Text type="secondary" style={{ fontSize: 13 }}>{i.decidedBy}, {fmtDateTime(i.decidedAt)}</Typography.Text>}
                </Space>
              )),
          },
        ]}
      />
      <RecordModal item={recording} onClose={() => setRecording(null)} />
      <CloseModal item={closing} onClose={() => setClosing(null)} />
    </Space>
  )
}

function useDone(onClose: () => void, text: string) {
  const qc = useQueryClient()
  const { message } = App.useApp()
  return () => {
    message.success(text)
    qc.invalidateQueries({ queryKey: ['payments'] })
    qc.invalidateQueries({ queryKey: ['dashboard'] })
    onClose()
  }
}

/** A transfer on the statement the system never got, applied to an invoice like a hand-recorded one. */
function RecordModal({ item, onClose }: { item: ReconciliationItem | null; onClose: () => void }) {
  const onError = useApiError()
  const [invoiceId, setInvoiceId] = useState<number | null>(null)
  const chosen = invoiceId ?? item?.suggestedInvoiceId ?? null
  const close = () => {
    setInvoiceId(null)
    onClose()
  }
  const done = useDone(close, 'Đã ghi khoản tiền vào hóa đơn')
  const record = useMutation({
    mutationFn: () => api<ReconciliationItem>(`/admin/reconciliations/items/${item!.id}/record`, json('POST', { invoiceId: chosen })),
    onSuccess: () => { done() },
    onError,
  })
  return (
    <Modal
      title="Ghi khoản tiền vào hóa đơn"
      open={item !== null}
      onCancel={close}
      onOk={() => record.mutate()}
      okText="Ghi"
      okButtonProps={{ disabled: chosen === null }}
      confirmLoading={record.isPending}
      destroyOnHidden
    >
      {item && (
        <Typography.Paragraph>
          {formatVnd(item.bankAmount ?? 0)} ngày {vnDay(item.bankDay)}, mã {item.bankReference} — nội dung “{item.bankContent}”
        </Typography.Paragraph>
      )}
      <Typography.Paragraph type="secondary">Luật trả thiếu, trả thừa, trả muộn giữ như khi ghi tay một giao dịch.</Typography.Paragraph>
      <InvoiceSearchSelect
        value={chosen}
        onChange={setInvoiceId}
        initial={item?.suggestedInvoiceId ? { id: item.suggestedInvoiceId, code: item.suggestedInvoiceCode! } : null}
      />
    </Modal>
  )
}

function CloseModal({ item, onClose }: { item: ReconciliationItem | null; onClose: () => void }) {
  const onError = useApiError()
  const [form] = Form.useForm<{ note: string }>()
  const done = useDone(onClose, 'Đã đóng chỗ lệch')
  const close = useMutation({
    mutationFn: (note: string) => api<ReconciliationItem>(`/admin/reconciliations/items/${item!.id}/close`, json('POST', { note })),
    onSuccess: () => { done() },
    onError,
  })
  const noteLength = (_: unknown, v?: string) => {
    const n = (v ?? '').trim().length
    return n >= 10 && n <= 500 ? Promise.resolve() : Promise.reject(new Error('Ghi chú cần từ 10 đến 500 ký tự'))
  }
  return (
    <Modal
      title={item ? `Đóng chỗ lệch: ${KIND[item.kind].label}` : ''}
      open={item !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Đóng chỗ lệch"
      confirmLoading={close.isPending}
      destroyOnHidden
    >
      <Typography.Paragraph type="secondary">Ghi rõ vì sao chỗ lệch này không cần sửa, ví dụ khoản không phải tiền KTX.</Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={(v) => close.mutate(v.note.trim())} preserve={false}>
        <Form.Item name="note" label="Ghi chú" rules={[{ validator: noteLength }]}>
          <Input.TextArea rows={3} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
