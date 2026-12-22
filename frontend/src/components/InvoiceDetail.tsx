import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Descriptions, Grid, Image, InputNumber, Space, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { INVOICE_STATUS, invoiceStatusLabel, TRANSACTION_RESULT, json, type Invoice, type PaymentTransaction, type UtilityDetail } from '../api/types'
import { formatCountdown, useCountdown, type ServerTime } from '../lib/countdown'
import { formatVnd, moneyInput } from '../lib/format'
import { shareLabels } from '../lib/invoice'
import { useApiError } from '../lib/useApiError'
import { fmtDateTime } from '../pages/TermsPage'
import { PaymentReportBox } from './PaymentReportBox'

// Lát 29: "2.500.000 ₫" stays on one line in a narrow phone column (the browser broke it before "₫").
const money = (v: number) => <span style={{ whiteSpace: 'nowrap' }}>{formatVnd(v)}</span>

/**
 * One invoice: lines, totals, and while money is owed the VietQR code with the transfer details.
 * `server` turns on the payment deadline countdown (student page); `showTransactions` lists matched transfers (staff).
 */
export function InvoiceDetail({ invoice, server, showTransactions, viewer = 'student' }: {
  invoice: Invoice
  server?: ServerTime
  showTransactions?: boolean
  viewer?: 'student' | 'staff'
}) {
  const p = invoice.payment
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Table
        size="small"
        pagination={false}
        rowKey={(_, i) => String(i)}
        dataSource={invoice.lines}
        columns={[
          { title: 'Khoản', dataIndex: 'description' },
          { title: 'Số tiền', dataIndex: 'amount', align: 'right', render: money },
        ]}
        summary={() => (
          <>
            <Table.Summary.Row>
              <Table.Summary.Cell index={0}><Typography.Text strong>Tổng cộng</Typography.Text></Table.Summary.Cell>
              <Table.Summary.Cell index={1} align="right"><Typography.Text strong>{money(invoice.amount)}</Typography.Text></Table.Summary.Cell>
            </Table.Summary.Row>
            <Table.Summary.Row>
              <Table.Summary.Cell index={0}>Đã trả</Table.Summary.Cell>
              <Table.Summary.Cell index={1} align="right">{money(invoice.paidAmount)}</Table.Summary.Cell>
            </Table.Summary.Row>
            <Table.Summary.Row>
              <Table.Summary.Cell index={0}>Còn lại</Table.Summary.Cell>
              <Table.Summary.Cell index={1} align="right"><Typography.Text strong type={invoice.remaining > 0 ? 'danger' : undefined}>{money(invoice.remaining)}</Typography.Text></Table.Summary.Cell>
            </Table.Summary.Row>
          </>
        )}
      />
      {invoice.note && <Typography.Text type="secondary">{invoice.note}</Typography.Text>}
      {invoice.utility.length > 0 && <UtilityBreakdown rows={invoice.utility} viewer={viewer} />}
      {p && (
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 16, alignItems: 'flex-start' }}>
          <Image src={p.qrUrl} alt={`Mã QR chuyển khoản ${formatVnd(p.amount)} cho hóa đơn ${invoice.code}`} width={220} preview={false} />
          <Descriptions size="small" column={1} style={{ flex: 1, minWidth: 220 }}>
            <Descriptions.Item label="Số tiền">{formatVnd(p.amount)}</Descriptions.Item>
            <Descriptions.Item label="Số tài khoản"><Typography.Text copyable>{p.accountNo}</Typography.Text></Descriptions.Item>
            <Descriptions.Item label="Tên tài khoản">{p.accountName}</Descriptions.Item>
            <Descriptions.Item label="Nội dung chuyển khoản"><Typography.Text copyable strong>{p.content}</Typography.Text></Descriptions.Item>
            {server && invoice.dueAt && (
              <Descriptions.Item label="Hạn thanh toán"><Deadline dueAt={invoice.dueAt} server={server} /></Descriptions.Item>
            )}
          </Descriptions>
        </div>
      )}
      {p && <Typography.Text type="secondary">Ghi đúng nội dung <b>{p.content}</b> để hệ thống tự ghi nhận. Trả thiếu thì chuyển thêm phần còn lại với cùng nội dung.</Typography.Text>}
      {viewer === 'student' && <PaymentReportBox invoice={invoice} />}
      {p && invoice.simulateEnabled && <SimulateTransfer key={invoice.remaining} invoice={invoice} />}
      {showTransactions && <TransactionsTable transactions={invoice.transactions} />}
    </Space>
  )
}

/** One span: a Descriptions cell lays out its children as flex items, which stacked "còn" letter by letter on a phone. */
function Deadline({ dueAt, server }: { dueAt: string; server: ServerTime }) {
  const left = useCountdown(dueAt, server)
  return (
    <span>
      còn <Typography.Text strong style={{ whiteSpace: 'nowrap' }}>{formatCountdown(left)}</Typography.Text> <span style={{ whiteSpace: 'nowrap' }}>({fmtDateTime(dueAt)})</span>
    </span>
  )
}

/** Demo profile only: a fake transfer through the same service as the bank webhook. */
function SimulateTransfer({ invoice }: { invoice: Invoice }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [amount, setAmount] = useState<number | null>(invoice.remaining)
  const simulate = useMutation({
    mutationFn: () => api<PaymentTransaction>('/demo/payments/simulate', json('POST', { invoiceCode: invoice.code, amount })),
    onSuccess: (tx) => {
      message.success(`Đã giả lập chuyển khoản ${formatVnd(tx.amount)}: ${TRANSACTION_RESULT[tx.result].label}`)
      qc.invalidateQueries()
    },
    onError,
  })
  return (
    <Space wrap>
      <Tag color="magenta">Demo</Tag>
      <InputNumber<number> min={1} step={100000} style={{ width: 180 }} value={amount} onChange={setAmount} {...moneyInput} addonAfter="₫" aria-label="Số tiền giả lập" />
      <Button onClick={() => simulate.mutate()} loading={simulate.isPending} disabled={!amount}>Giả lập đã chuyển khoản</Button>
    </Space>
  )
}

export function TransactionsTable({ transactions }: { transactions: PaymentTransaction[] }) {
  return (
    <Table
      scroll={{ x: 'max-content' }}
      size="small"
      rowKey="id"
      pagination={false}
      dataSource={transactions}
      locale={{ emptyText: 'Chưa có giao dịch nào' }}
      columns={[
        { title: 'Thời gian', dataIndex: 'receivedAt', render: fmtDateTime },
        { title: 'Số tiền', dataIndex: 'amount', align: 'right', render: formatVnd },
        { title: 'Kết quả', dataIndex: 'result', render: (r: PaymentTransaction['result']) => <Tag color={TRANSACTION_RESULT[r].color}>{TRANSACTION_RESULT[r].label}</Tag> },
        { title: 'Cần hoàn', dataIndex: 'refundDue', align: 'right', render: (v: number, t) => (v > 0 ? `${formatVnd(v)}${t.refundedAmount >= v ? ' (đã hoàn)' : ''}` : '—') },
      ]}
    />
  )
}

export function InvoiceStatusTag({ status, paidAmount }: { status: Invoice['status']; paidAmount?: number }) {
  return <Tag color={INVOICE_STATUS[status].color}>{invoiceStatusLabel(status, paidAmount)}</Tag>
}

/** How a UTILITY invoice was computed, room by room (spec slice 8 §5): excess over quota × price, split by nights. */
function UtilityBreakdown({ rows, viewer }: { rows: UtilityDetail[]; viewer: 'student' | 'staff' }) {
  const labels = shareLabels(viewer)
  const { md } = Grid.useBreakpoint()
  // Six columns need 720px: on a phone the student would have to scroll sideways to reach their own share.
  if (viewer === 'student' && !md) {
    return (
      <div>
        <Typography.Text strong>Cách tính điện nước</Typography.Text>
        {rows.map((r) => (
          <Descriptions key={r.room} size="small" column={1} title={`Phòng ${r.room}`} style={{ marginTop: 8 }}>
            <Descriptions.Item label="Điện: dùng / định mức">{r.elecUsed} / {r.elecQuota} kWh</Descriptions.Item>
            <Descriptions.Item label="Điện vượt">{r.elecExcess} kWh × {formatVnd(r.elecPrice)}</Descriptions.Item>
            <Descriptions.Item label="Nước: dùng / định mức">{r.waterUsed} / {r.waterQuota} m³</Descriptions.Item>
            <Descriptions.Item label="Nước vượt">{r.waterExcess} m³ × {formatVnd(r.waterPrice)}</Descriptions.Item>
            <Descriptions.Item label="Cả phòng">{formatVnd(r.roomTotal)}</Descriptions.Item>
            <Descriptions.Item label={labels.nights}>{r.nights}/{r.roomNights}</Descriptions.Item>
            <Descriptions.Item label={labels.amount}><Typography.Text strong>{formatVnd(r.amount)}</Typography.Text></Descriptions.Item>
          </Descriptions>
        ))}
      </div>
    )
  }
  return (
    <Table
      size="small"
      pagination={false}
      rowKey="room"
      dataSource={rows}
      scroll={{ x: 720 }}
      title={() => <Typography.Text strong>Cách tính điện nước</Typography.Text>}
      columns={[
        { title: 'Phòng', dataIndex: 'room' },
        { title: 'Điện: dùng / định mức / vượt', render: (_: unknown, r: UtilityDetail) => `${r.elecUsed} / ${r.elecQuota} / ${r.elecExcess} kWh × ${formatVnd(r.elecPrice)}` },
        { title: 'Nước: dùng / định mức / vượt', render: (_: unknown, r: UtilityDetail) => `${r.waterUsed} / ${r.waterQuota} / ${r.waterExcess} m³ × ${formatVnd(r.waterPrice)}` },
        { title: 'Cả phòng', dataIndex: 'roomTotal', align: 'right', render: formatVnd },
        { title: labels.nights, render: (_: unknown, r: UtilityDetail) => `${r.nights}/${r.roomNights}` },
        { title: labels.amount, dataIndex: 'amount', align: 'right', render: formatVnd },
      ]}
    />
  )
}
