import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Col, DatePicker, Modal, Popconfirm, Row, Space, Statistic, Table, Tag, Typography } from 'antd'
import type { Dayjs } from 'dayjs'
import { useState } from 'react'
import { api } from '../api/client'
import { json, UTILITY_PERIOD_STATUS, type UtilityPeriod, type UtilityRoomResult, type UtilityShare } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { formatVnd } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { monthLabel } from '../lib/readings'

/** Accountant: open a month, preview the split per room and student, then issue the UTILITY invoices (spec slice 8 §4–5). */
export function UtilityPeriodsPage() {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const canOpen = useHasRole('ACCOUNTANT', 'DORM_MANAGER')
  const canIssue = useHasRole('ACCOUNTANT')
  const [selected, setSelected] = useState<number>()
  const [month, setMonth] = useState<Dayjs | null>(null)
  const [room, setRoom] = useState<UtilityRoomResult | null>(null)

  const periods = useQuery({ queryKey: ['utility-periods'], queryFn: () => api<UtilityPeriod[]>('/admin/utility-periods') })
  const period = periods.data?.find((p) => p.id === selected) ?? periods.data?.[0]
  const rooms = useQuery({
    queryKey: ['utility-rooms', period?.id, period?.status, period?.previewedAt],
    enabled: period != null && period.status !== 'OPEN',
    queryFn: () => api<UtilityRoomResult[]>(`/admin/utility-periods/${period!.id}/rooms`),
  })
  const shares = useQuery({
    queryKey: ['utility-shares', period?.id, room?.roomId, period?.previewedAt, period?.status],
    enabled: room != null,
    queryFn: () => api<UtilityShare[]>(`/admin/utility-periods/${period!.id}/shares?roomId=${room!.roomId}`),
  })
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['utility-periods'] })
    qc.invalidateQueries({ queryKey: ['utility-readings'] })
  }

  const open = useMutation({
    mutationFn: (m: Dayjs) => api<UtilityPeriod>('/admin/utility-periods', json('POST', { month: m.format('YYYY-MM-01') })),
    onSuccess: (p) => {
      setMonth(null)
      setSelected(p.id)
      refresh()
    },
    onError,
  })
  const preview = useMutation({
    mutationFn: (id: number) => api<UtilityPeriod>(`/admin/utility-periods/${id}/preview`, { method: 'POST' }),
    onSuccess: refresh,
    onError,
  })
  const issue = useMutation({
    mutationFn: (id: number) => api<UtilityPeriod>(`/admin/utility-periods/${id}/issue`, { method: 'POST' }),
    onSuccess: (p) => {
      message.success(`Đã phát hành ${p.invoiceCount} hóa đơn và gửi email cho sinh viên`)
      refresh()
    },
    onError,
  })

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        title="Chốt điện nước"
        extra={canOpen && (
          <Space>
            <DatePicker picker="month" format="MM/YYYY" placeholder="Chọn tháng" value={month} onChange={setMonth} />
            <Button type="primary" disabled={!month} loading={open.isPending} onClick={() => month && open.mutate(month)}>Mở kỳ chốt</Button>
          </Space>
        )}
      >
        <Table
          rowKey="id"
          size="small"
          loading={periods.isLoading}
          dataSource={periods.data}
          pagination={false}
          rowSelection={{ type: 'radio', selectedRowKeys: period ? [period.id] : [], onChange: (keys) => setSelected(Number(keys[0])) }}
          onRow={(p) => ({ onClick: () => setSelected(p.id) })}
          columns={[
            { title: 'Tháng', dataIndex: 'month', render: monthLabel },
            { title: 'Trạng thái', dataIndex: 'status', render: (s: UtilityPeriod['status']) => <Tag color={UTILITY_PERIOD_STATUS[s].color}>{UTILITY_PERIOD_STATUS[s].label}</Tag> },
            { title: 'Tổng tiền', dataIndex: 'totalAmount', align: 'right', render: formatVnd },
            { title: 'Phòng vượt định mức', dataIndex: 'roomsOver', align: 'right' },
            { title: 'Hóa đơn', dataIndex: 'invoiceCount', align: 'right' },
          ]}
        />
      </Card>

      {period && (
        <Card
          title={`Tháng ${monthLabel(period.month)}`}
          extra={canIssue && period.status !== 'ISSUED' && (
            <Space>
              <Button loading={preview.isPending} onClick={() => preview.mutate(period.id)}>
                {period.status === 'PREVIEWED' ? 'Xem trước lại' : 'Xem trước'}
              </Button>
              <Popconfirm
                title="Phát hành hóa đơn điện nước?"
                description="Sau khi phát hành không sửa được chỉ số tháng này; sinh viên nhận email."
                disabled={period.status !== 'PREVIEWED'}
                onConfirm={() => issue.mutate(period.id)}
              >
                <Button type="primary" disabled={period.status !== 'PREVIEWED'} loading={issue.isPending}>Phát hành</Button>
              </Popconfirm>
            </Space>
          )}
        >
          <Space orientation="vertical" style={{ width: '100%' }}>
            {period.status === 'OPEN' && (
              <Alert type="info" showIcon title="Nhập đủ chỉ số các phòng có người ở ở trang Chỉ số điện nước, rồi bấm Xem trước." />
            )}
            {period.emptyRoomsWithUsage.length > 0 && (
              <Alert type="warning" showIcon
                title={`Phòng trống mà công tơ vẫn chạy (không tính tiền cho ai): ${period.emptyRoomsWithUsage.map((r) => `${r.buildingCode}-${r.roomNumber}`).join(', ')}`} />
            )}
            {period.status !== 'OPEN' && (
              <Row gutter={16}>
                <Col xs={12} md={6}><Statistic title="Tổng tiền điện nước" value={formatVnd(period.totalAmount)} /></Col>
                <Col xs={12} md={6}><Statistic title="Phòng vượt định mức" value={period.roomsOver} /></Col>
                <Col xs={12} md={6}><Statistic title="Đơn giá điện" value={formatVnd(period.elecPrice ?? rooms.data?.[0]?.elecPrice ?? 0)} /></Col>
                <Col xs={12} md={6}><Statistic title="Đơn giá nước" value={formatVnd(period.waterPrice ?? rooms.data?.[0]?.waterPrice ?? 0)} /></Col>
              </Row>
            )}
            {period.status !== 'OPEN' && (
              <Table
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
        <Table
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
