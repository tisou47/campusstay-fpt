import { useQuery } from '@tanstack/react-query'
import { Card, Collapse, Flex, Space, Typography } from 'antd'
import { api } from '../../api/client'
import type { ClockInfo, Invoice } from '../../api/types'
import { InvoiceDetail, InvoiceStatusTag } from '../../components/InvoiceDetail'
import { PageHeader } from '../../components/ui/PageHeader'
import { QueryState } from '../../components/ui/QueryState'
import { formatVnd } from '../../lib/format'
import { fmtDateTime } from './format'

/** The student's invoices across terms, newest first. Lát 29: what is owed and by when lead each card. */
export function InvoicesPage() {
  const query = useQuery({ queryKey: ['me', 'invoices'], queryFn: () => api<Invoice[]>('/me/invoices') })
  // Business time (the demo clock), not the browser's. Same key as DemoClockBar; without it nothing is called overdue.
  const { data: clock } = useQuery({ queryKey: ['clock'], queryFn: () => api<ClockInfo>('/clock') })
  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      <PageHeader title="Hóa đơn của bạn" />
      <QueryState query={query} errorText="Không tải được hóa đơn." isEmpty={(d) => d.length === 0} empty="Bạn chưa có hóa đơn nào.">
        {(list) => (
          <Space orientation="vertical" size={12} style={{ width: '100%' }}>
            {list.map((i) => <InvoiceCard key={i.id} invoice={i} now={clock?.now} />)}
          </Space>
        )}
      </QueryState>
    </Space>
  )
}

function InvoiceCard({ invoice: i, now }: { invoice: Invoice; now?: string }) {
  const owing = i.status === 'UNPAID' || i.status === 'PARTIALLY_PAID'
  const overdue = owing && !!i.dueAt && !!now && Date.parse(i.dueAt) < Date.parse(now)
  return (
    <Card styles={{ body: { padding: 16 } }}>
      <Flex justify="space-between" align="flex-start" gap={12} wrap>
        <div>
          <Typography.Text type="secondary" style={{ fontSize: 13 }}>{owing ? 'Còn phải trả' : 'Số tiền'}</Typography.Text>
          <div className="cs-amount" style={{ fontSize: 26, fontWeight: 700, lineHeight: 1.2, fontVariantNumeric: 'tabular-nums' }}>
            {formatVnd(owing ? i.remaining : i.amount)}
          </div>
        </div>
        {owing && i.dueAt && <Typography.Text strong type={overdue ? 'danger' : undefined}>{overdue ? 'Quá hạn' : 'Hạn'} {fmtDateTime(i.dueAt)}</Typography.Text>}
      </Flex>
      <Flex gap={8} wrap align="center" style={{ marginTop: 8, fontSize: 13 }}>
        <Typography.Text>{i.code}</Typography.Text>
        <Typography.Text type="secondary">Kỳ {i.termName}</Typography.Text>
        <InvoiceStatusTag status={i.status} paidAmount={i.paidAmount} />
      </Flex>
      <Collapse ghost size="small" style={{ marginTop: 8, marginInline: -12 }}
        items={[{ key: 'detail', label: i.payment ? 'Xem chi tiết và cách trả' : 'Xem chi tiết', children: <InvoiceDetail invoice={i} showTransactions /> }]} />
    </Card>
  )
}
