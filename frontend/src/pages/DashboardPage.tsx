import { useQuery, type UseQueryResult } from '@tanstack/react-query'
import { Badge, Button, Card, Col, List, Progress, Row, Select, Skeleton, Space, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, download } from '../api/client'
import {
  APPLICATION_STATUS, REVENUE_KIND,
  type ApplicationStatus, type ApplicationsSummary, type DebtSummary, type Debtor, type Occupancy, type OccupancyBucket,
  type RefundQueueItem, type Revenue, type RevenueKind, type Term, type TodoItem,
} from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { barPercents, monthLabel, percent } from '../lib/dashboard'
import { formatVnd } from '../lib/format'
import { colors } from '../theme'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatCard } from '../components/ui/StatCard'
import { StatusTag } from '../components/ui/StatusTag'
import { DataTable } from '../components/ui/DataTable'
import { HomePage } from './HomePage'

const GENDER_LABEL = { MALE: 'Nam', FEMALE: 'Nữ' } as const

/** "Tổng quan" (spec slice 9 §4): the staff landing page. Each part calls only the API its viewer may read (§3.7). */
export function DashboardPage() {
  const isStaff = useHasRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')
  return isStaff ? <Dashboard /> : <HomePage />
}

function Dashboard() {
  const money = useHasRole('DORM_MANAGER', 'ACCOUNTANT')
  const [termId, setTermId] = useState<number | undefined>()
  const q = termId ? `?termId=${termId}` : ''
  const terms = useQuery({ queryKey: ['terms'], queryFn: () => api<Term[]>('/admin/terms') })
  const occupancy = useQuery({ queryKey: ['dashboard', 'occupancy', termId], queryFn: () => api<Occupancy>(`/dashboard/occupancy${q}`) })
  const applications = useQuery({
    queryKey: ['dashboard', 'applications', termId],
    queryFn: () => api<ApplicationsSummary>(`/dashboard/applications${q}`),
  })
  const todo = useQuery({ queryKey: ['dashboard', 'todo'], queryFn: () => api<TodoItem[]>('/dashboard/todo') })
  const revenue = useQuery({
    queryKey: ['dashboard', 'revenue', termId],
    queryFn: () => api<Revenue>(`/dashboard/revenue${q}${q ? '&' : '?'}months=6`),
    enabled: money,
  })
  const debts = useQuery({
    queryKey: ['dashboard', 'debts', termId],
    queryFn: () => api<DebtSummary>(`/dashboard/debts${q}${q ? '&' : '?'}size=10`),
    enabled: money,
  })
  const refunds = useQuery({ queryKey: ['payments', 'refund-queue'], queryFn: () => api<RefundQueueItem[]>('/admin/refund-queue'), enabled: money })
  const term = occupancy.data?.term
  // While the figures load, the name still comes from the term the user picked (lát 27 left "Tiền thu kỳ " blank).
  const revenueTerm = revenue.data?.term?.name ?? term?.name ?? terms.data?.find((t) => t.id === termId)?.name

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Tổng quan" extra={
        <Space>
          <Typography.Text>Kỳ</Typography.Text>
          <Select style={{ width: 200 }} value={termId ?? term?.id} placeholder="Chưa có kỳ" aria-label="Kỳ"
            options={(terms.data ?? []).map((t) => ({ value: t.id, label: t.name }))} onChange={setTermId} />
        </Space>
      } />

      <Row gutter={[20, 20]}>
        <Col xs={24} md={money ? 6 : 24}>
          <StatCard title="Tỷ lệ lấp đầy" query={occupancy} errorText="Không tải được tỷ lệ lấp đầy."
            value={(d) => percent(d.total.rate)}
            footer={({ total }) => (
              <Typography.Text type="secondary">
                {total.checkedIn} đang ở · {total.assigned} đã xếp chờ nhận · {total.vacant} trống / {total.usableBeds} giường dùng được
                {total.maintenanceBeds > 0 && ` · ${total.maintenanceBeds} giường bảo trì`}
              </Typography.Text>
            )} />
        </Col>
        {money && (
          <>
            <Col xs={24} md={6}>
              <StatCard title={revenueTerm ? `Tiền thu kỳ ${revenueTerm}` : 'Tiền thu'} query={revenue} errorText="Không tải được tiền thu."
                value={(d) => formatVnd(d.total)}
                footer={() => <Typography.Text type="secondary">Chỉ tính kỳ đang chọn, đã trừ khoản đã hoàn.</Typography.Text>} />
            </Col>
            <Col xs={24} md={6}>
              <StatCard title="Công nợ" query={debts} errorText="Không tải được công nợ."
                value={(d) => formatVnd(d.total)}
                footer={(d) => <Typography.Text type="danger">Quá hạn: {formatVnd(d.overdue)}</Typography.Text>} />
            </Col>
            <Col xs={24} md={6}>
              <StatCard title="Cần hoàn" query={refunds} errorText="Không tải được khoản cần hoàn."
                value={(d) => formatVnd(d.reduce((s, r) => s + Number(r.amount), 0))}
                footer={(d) => <Typography.Text type="secondary">{d.length} khoản chờ chuyển trả</Typography.Text>} />
            </Col>
          </>
        )}
      </Row>

      <Row gutter={[20, 20]}>
        <Col xs={24} lg={14}>
          <Card title="Lấp đầy theo tòa và loại phòng">
            <QueryState query={occupancy} errorText="Không tải được số lấp đầy."
              isEmpty={(d) => d.buildings.length === 0 && d.roomTypes.length === 0} empty="Chưa có tòa nhà hay loại phòng nào." skeleton={<Skeleton active paragraph={{ rows: 8 }} />}>
              {(d) => (
                <>
                  <OccupancyTable rows={d.buildings} first="Tòa" />
                  <OccupancyTable rows={d.roomTypes} first="Loại phòng" />
                </>
              )}
            </QueryState>
          </Card>
        </Col>
        <Col xs={24} lg={10}>
          <Card title="Việc hôm nay">
            <QueryState query={todo} errorText="Không tải được việc hôm nay." isEmpty={(d) => d.length === 0}
              empty="Không có việc nào cần làm hôm nay." skeleton={<Skeleton active paragraph={{ rows: 6 }} />}>
              {(d) => <TodoList items={d} />}
            </QueryState>
          </Card>
          <Card title="Đơn đăng ký của kỳ" style={{ marginTop: 20 }}>
            <QueryState query={applications} errorText="Không tải được đơn đăng ký."
              isEmpty={(d) => d.term === null} empty="Chưa có kỳ nào để xem đơn đăng ký.">
              {(d) => (
                <>
                  <Space wrap>
                    {Object.entries(d.byStatus).map(([s, n]) => (
                      <Tag key={s} color={APPLICATION_STATUS[s as ApplicationStatus]?.color}>
                        {APPLICATION_STATUS[s as ApplicationStatus]?.label ?? s}: {n}
                      </Tag>
                    ))}
                  </Space>
                  <Typography.Paragraph type="secondary" style={{ marginTop: 8, marginBottom: 0 }}>
                    Suất còn trống:{' '}
                    {d.quota.filter((r) => r.capacity > 0)
                      .map((r) => `${r.roomTypeName} ${GENDER_LABEL[r.gender]} ${r.remaining}`).join(' · ') || '—'}
                  </Typography.Paragraph>
                </>
              )}
            </QueryState>
          </Card>
        </Col>
      </Row>

      {money && (
        <Row gutter={[20, 20]}>
          <Col xs={24} lg={10}>
            <Card title="Dòng tiền 6 tháng gần nhất của cả KTX (mọi kỳ)">
              <QueryState query={revenue} errorText="Không tải được tiền thu." skeleton={<Skeleton active paragraph={{ rows: 6 }} />}>
                {(d) => (
                  <>
                    <MonthBars months={d.months} />
                    <Typography.Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0 }}>
                      Kỳ {d.term?.name}:{' '}
                      {(Object.keys(REVENUE_KIND) as RevenueKind[]).map((k) => `${REVENUE_KIND[k]} ${formatVnd(d.byKind[k])}`).join(' · ')}
                      <br />
                      Chờ hoàn (đang giữ hộ, chưa chuyển trả): {formatVnd(d.pendingRefund)}
                    </Typography.Paragraph>
                  </>
                )}
              </QueryState>
            </Card>
          </Col>
          <Col xs={24} lg={14}>
            <TopDebtors query={debts} termId={termId} />
          </Col>
        </Row>
      )}
    </Space>
  )
}

function OccupancyTable({ rows, first }: { rows: OccupancyBucket[]; first: string }) {
  return (
    <DataTable<OccupancyBucket> size="small" rowKey="key" pagination={false} dataSource={rows} style={{ marginBottom: 16 }}
      columns={[
        { title: first, render: (_, r) => (r.gender ? `${r.label} · ${GENDER_LABEL[r.gender]}` : r.label) },
        { title: 'Đang ở', dataIndex: 'checkedIn', align: 'right' },
        { title: 'Đã xếp', dataIndex: 'assigned', align: 'right' },
        { title: 'Trống', dataIndex: 'vacant', align: 'right' },
        { title: 'Giường', dataIndex: 'usableBeds', align: 'right' },
        { title: 'Lấp đầy', width: 150, render: (_, r) => <Progress percent={r.rate} format={() => percent(r.rate)} size="small" /> },
      ]} />
  )
}

function TodoList({ items }: { items: TodoItem[] }) {
  const navigate = useNavigate()
  return (
    <List size="small" dataSource={items} renderItem={(t) => (
      <List.Item actions={[<Button key="open" type="link" size="small" onClick={() => navigate(t.link)}>Mở</Button>]}>
        <Space>
          <Badge count={t.count} showZero overflowCount={999}
            style={t.count > 0 ? { background: colors.brand, color: '#1A1A1A' } : { background: colors.muted, color: colors.textSecondary }} />
          <Typography.Text type={t.count > 0 ? undefined : 'secondary'}>{t.label}</Typography.Text>
        </Space>
      </List.Item>
    )} />
  )
}

/** One antd progress bar per month (plan ruling 8: no chart library is installed, none added). */
function MonthBars({ months }: { months: Revenue['months'] }) {
  const heights = barPercents(months.map((m) => Number(m.amount)))
  return (
    <Space orientation="vertical" style={{ width: '100%' }} size={4}>
      {months.map((m, i) => (
        <Row key={m.month} gutter={8} align="middle" wrap={false}>
          <Col flex="72px"><Typography.Text>{monthLabel(m.month)}</Typography.Text></Col>
          <Col flex="auto"><Progress percent={heights[i]} showInfo={false} strokeColor={colors.brand} /></Col>
          <Col flex="130px" style={{ textAlign: 'right' }}><Typography.Text>{formatVnd(m.amount)}</Typography.Text></Col>
        </Row>
      ))}
    </Space>
  )
}

export const debtorColumns = [
  { title: 'MSSV', dataIndex: 'studentCode' },
  { title: 'Họ tên', dataIndex: 'fullName' },
  { title: 'Số HĐ', dataIndex: 'invoiceCount', align: 'right' as const },
  { title: 'Tổng nợ', dataIndex: 'amount', align: 'right' as const, render: (v: number) => formatVnd(v) },
  {
    title: 'Quá hạn lâu nhất', dataIndex: 'oldestOverdueDays',
    render: (d: number | null) => (d === null ? <Typography.Text type="secondary">Chưa tới hạn</Typography.Text>
      : <Typography.Text type="danger">{d} ngày</Typography.Text>),
  },
  { title: 'Tình trạng', dataIndex: 'staying', render: (s: boolean) => (s ? <StatusTag tone="success">Đang ở</StatusTag> : <StatusTag tone="neutral">Đã rời</StatusTag>) },
]

function TopDebtors({ query, termId }: { query: UseQueryResult<DebtSummary>; termId?: number }) {
  const navigate = useNavigate()
  return (
    <Card title="Sinh viên nợ nhiều nhất" extra={
      <Space>
        <Button onClick={() => navigate('/debts')}>Xem tất cả</Button>
        <Button onClick={() => download(`/dashboard/debts.csv${termId ? `?termId=${termId}` : ''}`, 'cong-no.csv')}>Xuất CSV</Button>
      </Space>
    }>
      <QueryState query={query} errorText="Không tải được danh sách nợ." skeleton={<Skeleton active paragraph={{ rows: 6 }} />}>
        {(d) => (
          <DataTable<Debtor> size="small" rowKey="studentId" pagination={false} dataSource={d.debtors.items} columns={debtorColumns}
            locale={{ emptyText: 'Không sinh viên nào còn nợ ở kỳ này.' }} />
        )}
      </QueryState>
    </Card>
  )
}
