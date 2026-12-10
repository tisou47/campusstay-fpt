import { useQuery } from '@tanstack/react-query'
import { Badge, Button, Card, Col, List, Progress, Row, Select, Space, Statistic, Table, Tag, Typography } from 'antd'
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
  const total = occupancy.data?.total

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <Space style={{ justifyContent: 'space-between', width: '100%' }} wrap>
        <Typography.Title level={3} style={{ margin: 0 }}>Tổng quan</Typography.Title>
        <Space>
          <Typography.Text>Kỳ</Typography.Text>
          <Select style={{ width: 200 }} value={termId ?? term?.id} placeholder="Chưa có kỳ"
            options={(terms.data ?? []).map((t) => ({ value: t.id, label: t.name }))} onChange={setTermId} />
        </Space>
      </Space>

      <Row gutter={[16, 16]}>
        <Col xs={24} md={money ? 6 : 24}>
          <Card loading={occupancy.isLoading}>
            <Statistic title="Tỷ lệ lấp đầy" value={total ? percent(total.rate) : '—'} />
            {total && (
              <Typography.Text type="secondary">
                {total.checkedIn} đang ở · {total.assigned} đã xếp chờ nhận · {total.vacant} trống / {total.usableBeds} giường dùng được
                {total.maintenanceBeds > 0 && ` · ${total.maintenanceBeds} giường bảo trì`}
              </Typography.Text>
            )}
          </Card>
        </Col>
        {money && (
          <>
            <Col xs={24} md={6}>
              <Card loading={revenue.isLoading}>
                <Statistic title={`Tiền thu kỳ ${revenue.data?.term?.name ?? ''}`} value={formatVnd(revenue.data?.total ?? 0)} />
                <Typography.Text type="secondary">
                  Tiền thực nhận, đã trừ khoản đã hoàn. Cọc đang giữ (không tính): {formatVnd(revenue.data?.deposits.held ?? 0)}
                </Typography.Text>
              </Card>
            </Col>
            <Col xs={24} md={6}>
              <Card loading={debts.isLoading}>
                <Statistic title="Công nợ" value={formatVnd(debts.data?.total ?? 0)} />
                <Typography.Text type="danger">Quá hạn: {formatVnd(debts.data?.overdue ?? 0)}</Typography.Text>
              </Card>
            </Col>
            <Col xs={24} md={6}>
              <Card loading={refunds.isLoading}>
                <Statistic title="Cần hoàn" value={formatVnd((refunds.data ?? []).reduce((s, r) => s + Number(r.amount), 0))} />
                <Typography.Text type="secondary">{refunds.data?.length ?? 0} khoản chờ chuyển trả</Typography.Text>
              </Card>
            </Col>
          </>
        )}
      </Row>

      <Row gutter={[16, 16]}>
        <Col xs={24} lg={14}>
          <Card title="Lấp đầy theo tòa và loại phòng" loading={occupancy.isLoading}>
            <OccupancyTable rows={occupancy.data?.buildings ?? []} first="Tòa" />
            <OccupancyTable rows={occupancy.data?.roomTypes ?? []} first="Loại phòng" />
          </Card>
        </Col>
        <Col xs={24} lg={10}>
          <Card title="Việc hôm nay" loading={todo.isLoading}>
            <TodoList items={todo.data ?? []} />
          </Card>
          <Card title="Đơn đăng ký của kỳ" style={{ marginTop: 16 }} loading={applications.isLoading}>
            <Space wrap>
              {Object.entries(applications.data?.byStatus ?? {}).map(([s, n]) => (
                <Tag key={s} color={APPLICATION_STATUS[s as ApplicationStatus]?.color}>
                  {APPLICATION_STATUS[s as ApplicationStatus]?.label ?? s}: {n}
                </Tag>
              ))}
            </Space>
            <Typography.Paragraph type="secondary" style={{ marginTop: 8, marginBottom: 0 }}>
              Suất còn trống:{' '}
              {(applications.data?.quota ?? []).filter((r) => r.capacity > 0)
                .map((r) => `${r.roomTypeName} ${GENDER_LABEL[r.gender]} ${r.remaining}`).join(' · ') || '—'}
            </Typography.Paragraph>
          </Card>
        </Col>
      </Row>

      {money && (
        <Row gutter={[16, 16]}>
          <Col xs={24} lg={10}>
            <Card title="Tiền thu 6 tháng gần nhất (mọi kỳ)" loading={revenue.isLoading}>
              {revenue.data && <MonthBars months={revenue.data.months} />}
              {revenue.data && (
                <Typography.Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0 }}>
                  Kỳ {revenue.data.term?.name}:{' '}
                  {(Object.keys(REVENUE_KIND) as RevenueKind[]).map((k) => `${REVENUE_KIND[k]} ${formatVnd(revenue.data!.byKind[k])}`).join(' · ')}
                  <br />
                  Cọc: đang giữ {formatVnd(revenue.data.deposits.held)} · đã quyết toán {formatVnd(revenue.data.deposits.settled)} · đã hoàn{' '}
                  {formatVnd(revenue.data.deposits.refunded)}
                  <br />
                  Chờ hoàn (đang giữ hộ, chưa chuyển trả): {formatVnd(revenue.data.pendingRefund)}
                </Typography.Paragraph>
              )}
            </Card>
          </Col>
          <Col xs={24} lg={14}>
            <TopDebtors data={debts.data} loading={debts.isLoading} termId={termId} />
          </Col>
        </Row>
      )}
    </Space>
  )
}

function OccupancyTable({ rows, first }: { rows: OccupancyBucket[]; first: string }) {
  return (
    <Table<OccupancyBucket> size="small" rowKey="key" pagination={false} dataSource={rows} style={{ marginBottom: 16 }}
      columns={[
        { title: first, render: (_, r) => (r.gender ? `${r.label} · ${GENDER_LABEL[r.gender]}` : r.label) },
        { title: 'Đang ở', dataIndex: 'checkedIn', align: 'right' },
        { title: 'Đã xếp', dataIndex: 'assigned', align: 'right' },
        { title: 'Trống', dataIndex: 'vacant', align: 'right' },
        { title: 'Giường', dataIndex: 'usableBeds', align: 'right' },
        { title: 'Lấp đầy', width: 180, render: (_, r) => <Progress percent={r.rate} format={() => percent(r.rate)} size="small" /> },
      ]} />
  )
}

function TodoList({ items }: { items: TodoItem[] }) {
  const navigate = useNavigate()
  return (
    <List size="small" dataSource={items} renderItem={(t) => (
      <List.Item actions={[<Button key="open" type="link" size="small" onClick={() => navigate(t.link)}>Mở</Button>]}>
        <Space>
          <Badge count={t.count} showZero color={t.count > 0 ? '#F37021' : '#d9d9d9'} overflowCount={999} />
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
          <Col flex="auto"><Progress percent={heights[i]} showInfo={false} strokeColor="#F37021" /></Col>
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
  { title: 'Tình trạng', dataIndex: 'staying', render: (s: boolean) => (s ? <Tag color="green">Đang ở</Tag> : <Tag>Đã rời</Tag>) },
]

function TopDebtors({ data, loading, termId }: { data?: DebtSummary; loading: boolean; termId?: number }) {
  const navigate = useNavigate()
  return (
    <Card title="Sinh viên nợ nhiều nhất" loading={loading} extra={
      <Space>
        <Button onClick={() => navigate('/debts')}>Xem tất cả</Button>
        <Button onClick={() => download(`/dashboard/debts.csv${termId ? `?termId=${termId}` : ''}`, 'cong-no.csv')}>Xuất CSV</Button>
      </Space>
    }>
      <Table<Debtor> size="small" rowKey="studentId" pagination={false} dataSource={data?.debtors.items ?? []} columns={debtorColumns} />
    </Card>
  )
}
