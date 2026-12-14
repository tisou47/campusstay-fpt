import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Button, Col, Row, Select, Skeleton, Space, Typography } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api, download } from '../api/client'
import { DEBT_KIND, type DebtKind, type DebtSummary, type Debtor, type Term } from '../api/types'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatCard } from '../components/ui/StatCard'
import { formatVnd } from '../lib/format'
import { debtorColumns } from './DashboardPage'

interface Filter {
  termId?: number
  kind?: DebtKind
  overdue?: 'true' | 'false'
  staying?: 'true' | 'false'
}

function query(f: Filter, extra: Record<string, string> = {}) {
  const p = new URLSearchParams(extra)
  Object.entries(f).forEach(([k, v]) => v !== undefined && p.set(k, String(v)))
  const s = p.toString()
  return s ? `?${s}` : ''
}

/** "Công nợ" (spec slice 9 §4): every open invoice by student, filtered, exported as CSV with the same filter. */
export function DebtsPage() {
  const [params] = useSearchParams()
  const [filter, setFilter] = useState<Filter>({ overdue: (params.get('overdue') as Filter['overdue']) ?? undefined })
  const [page, setPage] = useState(0)
  const set = (patch: Partial<Filter>) => {
    setFilter({ ...filter, ...patch })
    setPage(0)
  }
  const terms = useQuery({ queryKey: ['terms'], queryFn: () => api<Term[]>('/admin/terms') })
  const debts = useQuery({
    queryKey: ['debts', filter, page],
    queryFn: () => api<DebtSummary>(`/dashboard/debts${query(filter, { page: String(page), size: '50' })}`),
    placeholderData: keepPreviousData, // a new filter or page keeps the table and shows its spinner
  })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Công nợ" />
      <Space wrap>
        <Select allowClear placeholder="Mọi kỳ" style={{ width: 160 }} value={filter.termId}
          options={(terms.data ?? []).map((t) => ({ value: t.id, label: t.name }))} onChange={(v) => set({ termId: v })} />
        <Select allowClear placeholder="Mọi loại hóa đơn" style={{ width: 200 }} value={filter.kind}
          options={(Object.keys(DEBT_KIND) as DebtKind[]).map((k) => ({ value: k, label: DEBT_KIND[k] }))}
          onChange={(v) => set({ kind: v })} />
        <Select allowClear placeholder="Quá hạn và chưa tới hạn" style={{ width: 210 }} value={filter.overdue}
          options={[{ value: 'true', label: 'Đã quá hạn' }, { value: 'false', label: 'Chưa tới hạn' }]}
          onChange={(v) => set({ overdue: v })} />
        <Select allowClear placeholder="Còn ở và đã rời" style={{ width: 180 }} value={filter.staying}
          options={[{ value: 'true', label: 'Còn ở KTX' }, { value: 'false', label: 'Đã rời / chưa ở' }]}
          onChange={(v) => set({ staying: v })} />
        <Button type="primary" onClick={() => download(`/dashboard/debts.csv${query(filter)}`, 'cong-no.csv')}>Xuất CSV</Button>
      </Space>
      <Row gutter={[20, 20]}>
        <Col xs={24} md={8}><StatCard title="Tổng nợ" query={debts} errorText="Không tải được công nợ." value={(d) => formatVnd(d.total)} /></Col>
        <Col xs={24} md={8}>
          <StatCard title="Đã quá hạn" query={debts} errorText="Không tải được công nợ."
            value={(d) => <Typography.Text type="danger" style={{ fontSize: 'inherit' }}>{formatVnd(d.overdue)}</Typography.Text>} />
        </Col>
        <Col xs={24} md={8}><StatCard title="Chưa tới hạn" query={debts} errorText="Không tải được công nợ." value={(d) => formatVnd(d.notDue)} /></Col>
      </Row>
      <QueryState query={debts} errorText="Không tải được danh sách sinh viên nợ." skeleton={<Skeleton active paragraph={{ rows: 8 }} />}>
        {(d) => (
          <>
            <Typography.Text type="secondary">
              Theo loại: {(Object.keys(DEBT_KIND) as DebtKind[]).map((k) => `${DEBT_KIND[k]} ${formatVnd(d.byKind[k])}`).join(' · ')}
            </Typography.Text>
            <DataTable<Debtor> rowKey="studentId" loading={debts.isFetching} dataSource={d.debtors.items} columns={debtorColumns}
              locale={{ emptyText: 'Không sinh viên nào nợ theo bộ lọc này.' }} style={{ marginTop: 16 }}
              pagination={{ current: page + 1, pageSize: 50, total: d.debtors.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }} />
          </>
        )}
      </QueryState>
    </Space>
  )
}
