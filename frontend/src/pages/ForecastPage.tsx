import { useMutation, useQuery, useQueryClient, type UseQueryResult } from '@tanstack/react-query'
import { Alert, App, Button, Card, Col, Popconfirm, Progress, Row, Space, Typography } from 'antd'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { GENDER_LABEL, type Forecast, type ForecastCommentView, type ForecastHistory, type ForecastRoom, type PastTermView } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { PastTermModal } from '../components/PastTermModal'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatCard } from '../components/ui/StatCard'
import { StatusTag } from '../components/ui/StatusTag'
import { percent } from '../lib/dashboard'
import { forecastSteps } from '../lib/forecast'
import { formatVnd } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { colors } from '../theme'

const CONFIDENCE = { LOW: 'Thấp', MEDIUM: 'Trung bình' } as const
const orDash = (n: number | null, show: (n: number) => string = String) => (n === null ? '—' : show(n))

/** "Dự báo kỳ tới": figures by formula, a comment by AI (đặc tả du-bao-ky-toi 5.4). */
export function ForecastPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const query = useQuery({ queryKey: ['forecast'], queryFn: () => api<Forecast>('/forecast') })
  const f = query.data
  const steps = f ? forecastSteps(f) : []
  const known = f?.term && f.residents !== null

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title={f?.term ? `Dự báo kỳ tới: ${f.term.name}` : 'Dự báo kỳ tới'} extra={known && (
        <Typography.Text type="secondary">
          Dựa trên {f.termsUsed} kỳ{f.confidence && ` · Tin cậy: ${CONFIDENCE[f.confidence]}`}
        </Typography.Text>
      )} />
      {f && !f.term && (
        <Alert type="info" showIcon title={<>Chưa có kỳ nào sắp tới. Tạo kỳ ở trang <Link to="/terms">Kỳ học</Link> để xem dự báo.</>} />
      )}
      {f?.term && f.residents === null && (
        <Alert type="info" showIcon title="Chưa có số liệu kỳ cũ nào để dự báo. Nhập ít nhất một kỳ ở phần Số liệu kỳ cũ." />
      )}

      {(known || !f) && (
        <Row gutter={[20, 20]}>
          <Col xs={24} md={12} xl={6}>
            <StatCard title="Số người ở" query={query} value={(d) => orDash(d.residents)}
              footer={(d) => <Typography.Text type="secondary">trên {orDash(d.beds)} giường dùng được</Typography.Text>} />
          </Col>
          <Col xs={24} md={12} xl={6}>
            <StatCard title="Tỉ lệ lấp đầy" query={query} value={(d) => orDash(d.rate, percent)}
              footer={(d) => (
                <Typography.Text type="secondary">
                  {d.rateLow !== null && d.rateHigh !== null ? `Khoảng ${percent(d.rateLow)} đến ${percent(d.rateHigh)}` : 'Chưa đủ kỳ để tính khoảng'}
                </Typography.Text>
              )} />
          </Col>
          <Col xs={24} md={12} xl={6}>
            <StatCard title="Tiền phòng dự kiến" query={query} value={(d) => orDash(d.roomFee, formatVnd)}
              footer={(d) => (d.missingPrices.length > 0
                ? <Typography.Text type="danger">Chưa có giá: {d.missingPrices.join(', ')}</Typography.Text>
                : <Typography.Text type="secondary">Theo giá phòng của kỳ này</Typography.Text>)} />
          </Col>
          <Col xs={24} md={12} xl={6}>
            <StatCard title="Tỉ lệ gia hạn" query={query} value={(d) => orDash(d.renewalRate, percent)}
              footer={(d) => <Typography.Text type="secondary">Trả chậm điện nước: {orDash(d.latePercent, percent)}</Typography.Text>} />
          </Col>
        </Row>
      )}

      {known && (
        <Row gutter={[20, 20]}>
          <Col xs={24} xl={14}>
            <Card title="Theo loại phòng">
              <Typography.Paragraph type="secondary">Ước lượng thô: KTX càng ít người, số từng loại phòng càng dễ lệch.</Typography.Paragraph>
              <RoomTable rows={f.rooms} />
            </Card>
          </Col>
          <Col xs={24} xl={10}>
            <Card title="Cách tính">
              <ol style={{ margin: 0, paddingInlineStart: 20 }}>{steps.map((s) => <li key={s} style={{ marginBottom: 8 }}>{s}</li>)}</ol>
              <Typography.Paragraph type="secondary" style={{ margin: '8px 0 0' }}>
                Kỳ cũ đã đầy chỗ thì số người muốn ở có thể cao hơn số ghi được.
              </Typography.Paragraph>
            </Card>
            <Card title="Nhận xét" style={{ marginTop: 20 }}>
              {/* New figures drop the old comment. */}
              <AiComment key={JSON.stringify(f)} />
            </Card>
          </Col>
        </Row>
      )}

      <Card title="Tỉ lệ lấp đầy các kỳ">
        <QueryState query={query} errorText="Không tải được dự báo." isEmpty={(d) => d.history.length === 0} empty="Chưa có số liệu kỳ cũ nào.">
          {(d) => <RateBars f={d} />}
        </QueryState>
      </Card>
      {f && f.checks.length > 0 && <Checks f={f} />}
      <History query={query} canEdit={canEdit} />
    </Space>
  )
}

function RoomTable({ rows }: { rows: ForecastRoom[] }) {
  return (
    <DataTable<ForecastRoom> size="small" rowKey={(r) => `${r.roomTypeId}_${r.gender}`} pagination={false} dataSource={rows}
      columns={[
        { title: 'Loại phòng', render: (_, r) => `${r.roomTypeName} · ${GENDER_LABEL[r.gender]}` },
        { title: 'Giường', dataIndex: 'beds', align: 'right' },
        { title: 'Dự báo', dataIndex: 'residents', align: 'right' },
        { title: 'Đã trả tiền', dataIndex: 'paid', align: 'right' },
        {
          title: 'Thừa, thiếu',
          render: (_, r) => (r.shortBy > 0 ? <StatusTag tone="error">{`Thiếu ${r.shortBy} chỗ`}</StatusTag> : `Trống ${r.beds - r.residents}`),
        },
      ]} />
  )
}

/** One bar per term, on a 0–100 scale; the forecast is named, not only coloured. */
function RateBars({ f }: { f: Forecast }) {
  const bars = f.history.map((h) => ({ name: h.name, rate: h.rate, forecast: false }))
  if (f.term && f.rate !== null) bars.push({ name: `${f.term.name} (dự báo)`, rate: f.rate, forecast: true })
  return (
    <Space orientation="vertical" style={{ width: '100%' }} size={4}>
      {bars.map((b) => (
        <Row key={b.name} gutter={8} align="middle" wrap={false}>
          <Col flex="160px"><Typography.Text strong={b.forecast}>{b.name}</Typography.Text></Col>
          <Col flex="auto"><Progress percent={b.rate ?? 0} showInfo={false} strokeColor={b.forecast ? colors.info : colors.brand} aria-label={b.name} /></Col>
          <Col flex="64px" style={{ textAlign: 'right' }}><Typography.Text strong={b.forecast}>{orDash(b.rate, percent)}</Typography.Text></Col>
        </Row>
      ))}
    </Space>
  )
}

function Checks({ f }: { f: Forecast }) {
  return (
    <Card title="Chấm lại các kỳ cũ">
      <Typography.Paragraph type="secondary">
        Dùng công thức dự báo từng kỳ cũ chỉ với số liệu trước kỳ đó, rồi so với số thật.
        {f.averageError !== null && ` Trung bình lệch ${points(f.averageError)} điểm phần trăm.`}
      </Typography.Paragraph>
      <DataTable size="small" rowKey="term" pagination={false} dataSource={f.checks}
        columns={[
          { title: 'Kỳ', dataIndex: 'term' },
          { title: 'Dự báo', dataIndex: 'predicted', align: 'right', render: percent },
          { title: 'Thật', dataIndex: 'actual', align: 'right', render: percent },
          { title: 'Lệch (điểm %)', dataIndex: 'diff', align: 'right', render: (d: number) => (d > 0 ? '+' : '') + points(d) },
        ]} />
    </Card>
  )
}

const points = (n: number) => percent(n).slice(0, -1)

function AiComment() {
  // As RoomExplanation: no error toast, the figures stand without it.
  const ask = useMutation({ mutationFn: () => api<ForecastCommentView>('/forecast/comment', { method: 'POST' }) })
  const c = ask.data?.comment
  const failed = ask.isError || (ask.isSuccess && !c)
  return (
    <div aria-live="polite">
      {failed && <Typography.Paragraph type="secondary">Chưa có nhận xét của AI</Typography.Paragraph>}
      {!c && <Button loading={ask.isPending} onClick={() => ask.mutate()}>{failed ? 'Thử lại' : 'Nhận xét bằng AI'}</Button>}
      {c && (
        <>
          <Typography.Paragraph><StatusTag tone="info">AI viết</StatusTag> {c.tomTat}</Typography.Paragraph>
          <Points title="Đáng chú ý" points={c.dangChuY} />
          <Points title="Nên chuẩn bị" points={c.nenChuanBi} />
          <Typography.Text type="secondary">Do AI viết từ các số trên trang này, chỉ để tham khảo.</Typography.Text>
        </>
      )}
    </div>
  )
}

function Points({ title, points }: { title: string; points: string[] }) {
  if (points.length === 0) return null
  return (
    <>
      <Typography.Text strong>{title}</Typography.Text>
      <ul style={{ margin: '4px 0 12px', paddingInlineStart: 20 }}>{points.map((p, i) => <li key={i}>{p}</li>)}</ul>
    </>
  )
}

/** Every term used, newest first. Terms entered by hand carry their source and can be changed by a manager. */
function History({ query, canEdit }: { query: UseQueryResult<Forecast>; canEdit: boolean }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [editing, setEditing] = useState<PastTermView | null | undefined>()
  const past = useQuery({ queryKey: ['forecast', 'past-terms'], queryFn: () => api<PastTermView[]>('/admin/past-terms'), enabled: canEdit })
  const remove = useMutation({
    mutationFn: (id: number) => api(`/admin/past-terms/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      message.success('Đã xóa số liệu kỳ cũ')
      qc.invalidateQueries({ queryKey: ['forecast'] })
    },
    onError,
  })
  return (
    <Card title="Số liệu kỳ cũ" extra={canEdit && <Button onClick={() => setEditing(null)}>Thêm kỳ cũ</Button>}>
      <QueryState query={query} errorText="Không tải được số liệu kỳ cũ." isEmpty={(d) => d.history.length === 0} empty="Chưa có số liệu kỳ cũ nào.">
        {(d) => <DataTable<ForecastHistory> size="small" rowKey="name" pagination={false} dataSource={[...d.history].reverse()}
        columns={[
          { title: 'Kỳ', dataIndex: 'name' },
          { title: 'Nguồn', render: (_, h) => (h.manual ? <><StatusTag tone="neutral">Nhập tay</StatusTag> {h.source}</> : 'Hệ thống') },
          {
            title: 'Giường', align: 'right',
            render: (_, h) => <>{h.beds}{!h.bedsKnown && <><br /><Typography.Text type="secondary">theo số giường hiện tại</Typography.Text></>}</>,
          },
          { title: 'Người ở', dataIndex: 'residents', align: 'right' },
          { title: 'Gia hạn', align: 'right', render: (_, h) => (h.renewals === null ? 'không rõ' : h.renewals) },
          { title: 'Tỉ lệ gia hạn', align: 'right', render: (_, h) => orDash(h.renewalRate, percent) },
          { title: 'Trả chậm', align: 'right', render: (_, h) => orDash(h.latePercent, percent) },
          ...(canEdit ? [{
            title: '', key: 'actions',
            render: (_: unknown, h: ForecastHistory) => {
              const p = h.manual ? past.data?.find((x) => x.name === h.name) : undefined
              return p && (
                <Space>
                  <Button size="small" aria-label={`Sửa ${p.name}`} onClick={() => setEditing(p)}>Sửa</Button>
                  <Popconfirm title={`Xóa số liệu ${p.name}?`} okText="Xóa" cancelText="Hủy" onConfirm={() => remove.mutate(p.id)}>
                    <Button size="small" danger aria-label={`Xóa ${p.name}`}>Xóa</Button>
                  </Popconfirm>
                </Space>
              )
            },
          }] : []),
        ]} />}
      </QueryState>
      {canEdit && <PastTermModal term={editing} onClose={() => setEditing(undefined)} />}
    </Card>
  )
}
