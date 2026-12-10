import { useQuery } from '@tanstack/react-query'
import { Card, Collapse, Empty, Space, Typography } from 'antd'
import { api } from '../../api/client'
import type { Invoice } from '../../api/types'
import { InvoiceDetail, InvoiceStatusTag } from '../../components/InvoiceDetail'
import { formatVnd } from '../../lib/format'

/** The student's invoices across terms, newest first. */
export function InvoicesPage() {
  const { data, isLoading } = useQuery({ queryKey: ['me', 'invoices'], queryFn: () => api<Invoice[]>('/me/invoices') })
  if (isLoading) return <Card loading />
  return (
    <Card title="Hóa đơn của bạn">
      {data && data.length > 0 ? (
        <Collapse
          items={data.map((i) => ({
            key: i.id,
            label: (
              <Space wrap>
                <Typography.Text strong>{i.code}</Typography.Text>
                <span>Kỳ {i.termName}</span>
                <span>{formatVnd(i.amount)}</span>
                <InvoiceStatusTag status={i.status} paidAmount={i.paidAmount} />
              </Space>
            ),
            children: <InvoiceDetail invoice={i} showTransactions />,
          }))}
        />
      ) : (
        <Empty description="Bạn chưa có hóa đơn nào." />
      )}
    </Card>
  )
}
