import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Col, DatePicker, Modal, Popconfirm, Row, Select, Space, Statistic, Table, Tabs, Typography } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { StatusTag, toneFor } from '../components/ui/StatusTag'
import type { Dayjs } from 'dayjs'
import { useState } from 'react'
import { api, ApiErrorResponse } from '../api/client'
import {
  json, UTILITY_RUN_STATUS, type Term, type UtilityPeriod, type UtilityRoomResult, type UtilityRun, type UtilityShare,
} from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { formatVnd } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { monthLabel } from '../lib/readings'

type Missing = { buildingCode: string; roomNumber: string; month: string }

/**
 * Lát 24: months are opened for readings; once a term's last month has ended the accountant opens the term's run,
 * previews the split per room and student, then issues the UTILITY invoices.
 */
export function UtilityPeriodsPage() {
  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Chốt điện nước" />
      <Tabs
        items={[
          { key: 'months', label: 'Tháng nhập chỉ số', children: <MonthsTab /> },
          { key: 'runs', label: 'Điện nước theo kỳ', children: <RunsTab /> },
        ]}
      />
    </Space>
  )
}

function MonthsTab() {
  const qc = useQueryClient()
  const onError = useApiError()
  const canOpen = useHasRole('ACCOUNTANT', 'DORM_MANAGER')
  const [month, setMonth] = useState<Dayjs | null>(null)
  const periods = useQuery({ queryKey: ['utility-periods'], queryFn: () => api<UtilityPeriod[]>('/admin/utility-periods') })
  const open = useMutation({
    mutationFn: (m: Dayjs) => api<UtilityPeriod>('/admin/utility-periods', json('POST', { month: m.format('YYYY-MM-01') })),
    onSuccess: () => {
      setMonth(null)
      qc.invalidateQueries({ queryKey: ['utility-periods'] })
    },
    onError,
  })
  return (
    <Card
      title="Tháng nhập chỉ số"
      extra={canOpen && (
        <Space wrap>
          <DatePicker aria-label="Tháng" picker="month" format="MM/YYYY" placeholder="Chọn tháng" value={month} onChange={setMonth} />
          <Button type="primary" disabled={!month} loading={open.isPending} onClick={() => month && open.mutate(month)}>Mở tháng</Button>
        </Space>
      )}
    >
      <DataTable
        rowKey="id"
        size="small"
        loading={periods.isLoading}
        dataSource={periods.data}
        pagination={false}
        columns={[
          { title: 'Tháng', dataIndex: 'month', render: monthLabel },
          { title: 'Kỳ', dataIndex: 'termName', render: (t: string | null) => t ?? '—' },
          { title: 'Trạng thái', dataIndex: 'locked', render: (l: boolean) => (l ? <StatusTag tone="success">Đã khóa</StatusTag> : <StatusTag tone="info">Đang nhập</StatusTag>) },
        ]}
      />
    </Card>
  )
}

function RunsTab() {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const canOpen = useHasRole('ACCOUNTANT', 'DORM_MANAGER')
  const canIssue = useHasRole('ACCOUNTANT')
  const [selected, setSelected] = useState<number>()
  const [termId, setTermId] = useState<number>()
  const [room, setRoom] = useState<UtilityRoomResult | null>(null)
  const [missing, setMissing] = useState<Missing[]>([])

  const terms = useQuery({ queryKey: ['terms'], queryFn: () => api<Term[]>('/admin/terms'), enabled: canOpen })
  const runs = useQuery({ queryKey: ['utility-runs'], queryFn: () => api<UtilityRun[]>('/admin/utility-runs') })
  const run = runs.data?.find((r) => r.id === selected) ?? runs.data?.[0]
  const rooms = useQuery({
    queryKey: ['utility-run-rooms', run?.id, run?.status, run?.previewedAt],
    enabled: run != null && run.status !== 'OPEN',
    queryFn: () => api<UtilityRoomResult[]>(`/admin/utility-runs/${run!.id}/rooms`),
  })
  const shares = useQuery({
    queryKey: ['utility-run-shares', run?.id, room?.roomId, run?.previewedAt, run?.status],
    enabled: room != null,
    queryFn: () => api<UtilityShare[]>(`/admin/utility-runs/${run!.id}/shares?roomId=${room!.roomId}`),
  })
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['utility-runs'] })
    qc.invalidateQueries({ queryKey: ['utility-periods'] })
  }

  const open = useMutation({
    mutationFn: (id: number) => api<UtilityRun>('/admin/utility-runs', json('POST', { termId: id })),
    onSuccess: (r) => {
      setTermId(undefined)
      setSelected(r.id)
      refresh()
    },
    onError,
  })
  const preview = useMutation({
    mutationFn: (id: number) => api<UtilityRun>(`/admin/utility-runs/${id}/preview`, { method: 'POST' }),
    onMutate: () => setMissing([]),
    onSuccess: refresh,
    onError: (err) => {
      if (err instanceof ApiErrorResponse && err.code === 'MISSING_READINGS') setMissing((err.details?.rooms as Missing[]) ?? [])
      else onError(err)
    },
  })
  const issue = useMutation({
    mutationFn: (id: number) => api<UtilityRun>(`/admin/utility-runs/${id}/issue`, { method: 'POST' }),
    onSuccess: (r) => {
      message.success(`Đã phát hành ${r.invoiceCount} hóa đơn và gửi email cho sinh viên`)
      refresh()
    },
    onError,
  })

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        title="Điện nước theo kỳ"
        extra={canOpen && (
          <Space wrap>
            <Select aria-label="Kỳ" style={{ width: 180 }} placeholder="Chọn kỳ" value={termId} onChange={setTermId}
              options={terms.data?.map((t) => ({ value: t.id, label: t.name }))} />
            <Button type="primary" disabled={termId == null} loading={open.isPending} onClick={() => termId != null && open.mutate(termId)}>
              Mở đợt tính
            </Button>
          </Space>
        )}
      >
        <DataTable
          rowKey="id"
          size="small"
          loading={runs.isLoading}
          dataSource={runs.data}
          pagination={false}
          rowSelection={{ type: 'radio', selectedRowKeys: run ? [run.id] : [], onChange: (keys) => setSelected(Number(keys[0])) }}
          onRow={(r) => ({ onClick: () => setSelected(r.id) })}
          columns={[
            { title: 'Kỳ', dataIndex: 'termName' },
            { title: 'Các tháng', dataIndex: 'months', render: (m: string[]) => m.map(monthLabel).join(', ') },
            { title: 'Trạng thái', dataIndex: 'status', render: (s: UtilityRun['status']) => <StatusTag tone={toneFor(UTILITY_RUN_STATUS[s].color)}>{UTILITY_RUN_STATUS[s].label}</StatusTag> },
            { title: 'Tổng tiền', dataIndex: 'totalAmount', align: 'right', render: formatVnd },
            { title: 'Phòng vượt định mức', dataIndex: 'roomsOver', align: 'right' },
            { title: 'Hóa đơn', dataIndex: 'invoiceCount', align: 'right' },
          ]}
        />
      </Card>

      {run && (
        <Card
          title={`Điện nước kỳ ${run.termName}`}
          extra={canIssue && run.status !== 'ISSUED' && (
            <Space>
              <Button loading={preview.isPending} onClick={() => preview.mutate(run.id)}>
                {run.status === 'PREVIEWED' ? 'Xem trước lại' : 'Xem trước'}
              </Button>
              <Popconfirm
                title={`Phát hành ${run.invoiceCount} hóa đơn điện nước kỳ ${run.termName}?`}
                description="Sau khi phát hành không sửa được chỉ số các tháng của kỳ; sinh viên nhận email."
                disabled={run.status !== 'PREVIEWED'}
                onConfirm={() => issue.mutate(run.id)}
              >
                <Button type="primary" disabled={run.status !== 'PREVIEWED'} loading={issue.isPending}>Phát hành</Button>
              </Popconfirm>
            </Space>
          )}
        >
          <Space orientation="vertical" style={{ width: '100%' }}>
            {missing.length > 0 && (
              <Alert type="error" showIcon title="Chưa nhập đủ chỉ số, chưa xem trước được:"
                description={<ul style={{ margin: 0, paddingLeft: 18 }}>
                  {missing.map((m) => <li key={`${m.buildingCode}-${m.roomNumber}-${m.month}`}>{`${m.buildingCode}-${m.roomNumber} tháng ${monthLabel(m.month)}`}</li>)}
                </ul>} />
            )}
            {run.status === 'OPEN' && missing.length === 0 && (
              <Alert type="info" showIcon title="Nhập đủ chỉ số các tháng của kỳ ở trang Chỉ số điện nước, rồi bấm Xem trước." />
            )}
            {run.emptyRoomsWithUsage.length > 0 && (
              <Alert type="warning" showIcon
                title={`Phòng trống mà công tơ vẫn chạy (không tính tiền cho ai): ${run.emptyRoomsWithUsage.map((r) => `${r.buildingCode}-${r.roomNumber}`).join(', ')}`} />
            )}
            {run.status !== 'OPEN' && (
              <Row gutter={16}>
                <Col xs={12} md={6}><Statistic title="Tổng tiền điện nước" value={formatVnd(run.totalAmount)} /></Col>
                <Col xs={12} md={6}><Statistic title="Phòng vượt định mức" value={run.roomsOver} /></Col>
                <Col xs={12} md={6}><Statistic title="Đơn giá điện" value={formatVnd(run.elecPrice ?? rooms.data?.[0]?.elecPrice ?? 0)} /></Col>
                <Col xs={12} md={6}><Statistic title="Đơn giá nước" value={formatVnd(run.waterPrice ?? rooms.data?.[0]?.waterPrice ?? 0)} /></Col>
              </Row>
            )}
            {run.splitMode && (
              <Typography.Text type="secondary">
                Cách chia: {run.splitMode === 'EQUAL' ? 'chia đều cho mỗi sinh viên' : 'theo số đêm ở'}
              </Typography.Text>
            )}
            {run.status !== 'OPEN' && (
              <DataTable
                rowKey="roomId"
                size="small"
                loading={rooms.isLoading}
                dataSource={rooms.data}
                pagination={{ pageSize: 20 }}
                scroll={{ x: 900 }}
                onRow={(r) => ({ onClick: () => setRoom(r), style: { cursor: 'pointer' } })}
                columns={[
                  { title: 'Phòng', render: (_: unknown, r: UtilityRoomResult) => `${r.buildingCode}-${r.roomNumber}` },
                  { title: 'Đêm-người', dataIndex: 'totalNights', align: 'right' },
                  { title: 'Điện dùng / định mức (kWh)', render: (_: unknown, r: UtilityRoomResult) => `${r.elecUsed} / ${r.elecQuota}` },
                  { title: 'Nước dùng / định mức (m³)', render: (_: unknown, r: UtilityRoomResult) => `${r.waterUsed} / ${r.waterQuota}` },
                  { title: 'Tiền điện', dataIndex: 'elecAmount', align: 'right', render: formatVnd },
                  { title: 'Tiền nước', dataIndex: 'waterAmount', align: 'right', render: formatVnd },
                  { title: 'Cả phòng', dataIndex: 'total', align: 'right', render: (v: number) => <Typography.Text strong={v > 0}>{formatVnd(v)}</Typography.Text> },
                ]}
              />
            )}
          </Space>
        </Card>
      )}

      <Modal open={room != null} title={room && `Chia tiền phòng ${room.buildingCode}-${room.roomNumber}: ${formatVnd(room.total)}`}
        footer={null} onCancel={() => setRoom(null)} width={640}>
        <DataTable
          rowKey="bookingId"
          size="small"
          pagination={false}
          loading={shares.isLoading}
          dataSource={shares.data}
          columns={[
            { title: 'MSSV', dataIndex: 'studentCode' },
            { title: 'Họ tên', dataIndex: 'fullName' },
            { title: 'Số đêm', render: (_: unknown, s: UtilityShare) => `${s.nights}/${room?.totalNights ?? ''}` },
            { title: 'Phải trả', dataIndex: 'amount', align: 'right', render: formatVnd },
          ]}
          summary={(rows) => (
            <Table.Summary.Row>
              <Table.Summary.Cell index={0} colSpan={3}><Typography.Text strong>Cộng</Typography.Text></Table.Summary.Cell>
              <Table.Summary.Cell index={1} align="right">
                <Typography.Text strong>{formatVnd(rows.reduce((s, r) => s + Number(r.amount), 0))}</Typography.Text>
              </Table.Summary.Cell>
            </Table.Summary.Row>
          )}
        />
      </Modal>
    </Space>
  )
}
