import { useQuery } from '@tanstack/react-query'
import { Alert, Card, Col, Descriptions, Empty, List, Row, Space, Table, Tag, Typography } from 'antd'
import { api } from '../../api/client'
import { BOOKING_STATUS, CONDITION, REFUND_KIND, type InspectionRecord, type MyRoom, type Refund } from '../../api/types'
import { PhotoThumbs } from '../../components/PhotoThumbs'
import { formatVnd } from '../../lib/format'
import { bookingStatusLabel } from '../../lib/tasks'
import { fmtDate, fmtDateTime } from '../TermsPage'

/** "Phòng của tôi": room, roommates, check-in state, transfer history, inspection records with photos, refunds. */
export function MyRoomPage() {
  const { data, isLoading } = useQuery({ queryKey: ['me', 'room'], queryFn: () => api<MyRoom>('/me/room') })
  if (isLoading || !data) return <Card loading />
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <RoomCard room={data} />
      {data.history.length > 1 && (
        <Card title="Lịch sử đổi phòng trong kỳ">
          <Table rowKey="bookingId" size="small" pagination={false} dataSource={data.history}
            columns={[
              { title: 'Phòng / giường', dataIndex: 'room' },
              { title: 'Trạng thái', dataIndex: 'status', render: (s: keyof typeof BOOKING_STATUS) => <Tag color={BOOKING_STATUS[s].color}>{BOOKING_STATUS[s].label}</Tag> },
              { title: 'Ngày vào', dataIndex: 'checkInDate', render: fmtDate },
              { title: 'Ngày ra', dataIndex: 'checkOutDate', render: fmtDate },
              { title: 'Lý do', dataIndex: 'note' },
            ]} />
        </Card>
      )}
      <Records />
      <Refunds />
    </Space>
  )
}

function RoomCard({ room }: { room: MyRoom }) {
  if (room.status === 'NONE') return <Card><Empty description="Bạn chưa có phòng trong kỳ nào" /></Card>
  if (room.status === 'WAITING')
    return (
      <Card title={`Kỳ ${room.termName}`}>
        <Alert type="info" showIcon title="Đang chờ xếp phòng" description="Bạn đã thanh toán. Ban quản lý sẽ xếp phòng và gửi email cho bạn." />
      </Card>
    )
  return (
    <>
      <Card title={`Phòng của tôi — kỳ ${room.termName}`}>
        <Descriptions column={1} size="small" bordered>
          <Descriptions.Item label="Tòa">{room.buildingName}</Descriptions.Item>
          <Descriptions.Item label="Phòng">{room.roomNumber} (tầng {room.floor}, {room.roomTypeName})</Descriptions.Item>
          <Descriptions.Item label="Giường">{room.bedLabel}</Descriptions.Item>
          <Descriptions.Item label="Nhận phòng">
            {room.bookingStatus === 'CHECKED_IN'
              ? <Tag color="green">Đã nhận phòng ngày {fmtDate(room.checkInDate)}</Tag>
              : room.bookingStatus === 'ASSIGNED'
                ? <Tag color="blue">Chưa nhận phòng — mang CCCD/thẻ sinh viên tới quầy KTX</Tag>
                : <Tag color={room.bookingStatus === 'OVERSTAY' ? 'red' : 'orange'}>{bookingStatusLabel(room.bookingStatus ?? '')}</Tag>}
          </Descriptions.Item>
        </Descriptions>
      </Card>
      <Card title={`Bạn cùng phòng (${room.roommates.length})`}>
        {room.roommates.length === 0 && <Typography.Text type="secondary">Hiện chưa có ai.</Typography.Text>}
        <Row gutter={[12, 12]}>
          {room.roommates.map((m) => (
            <Col xs={24} sm={12} key={m.studentCode}>
              <Card size="small">
                <Typography.Text strong>{m.fullName}</Typography.Text>
                <br />
                <Typography.Text type="secondary">{m.studentCode} · Khóa {m.cohort} · Ngành {m.major}</Typography.Text>
              </Card>
            </Col>
          ))}
        </Row>
      </Card>
    </>
  )
}

function Records() {
  const { data } = useQuery({ queryKey: ['me', 'inspections'], queryFn: () => api<InspectionRecord[]>('/me/inspections') })
  if (!data?.length) return null
  return (
    <Card title="Biên bản tài sản">
      <List
        dataSource={data}
        renderItem={(r) => (
          <List.Item key={r.id}>
            <Space orientation="vertical" style={{ width: '100%' }}>
              <Typography.Text strong>{r.kind === 'CHECK_IN' ? 'Biên bản nhận phòng' : 'Biên bản trả phòng'} — {fmtDateTime(r.createdAt)}</Typography.Text>
              <Space wrap>
                {r.items.map((i) => (
                  <Tag key={i.code} color={CONDITION[i.condition].color}>{i.name}: {CONDITION[i.condition].label}{i.note ? ` (${i.note})` : ''}</Tag>
                ))}
              </Space>
              {r.note && <Typography.Text type="secondary">{r.note}</Typography.Text>}
              <PhotoThumbs ids={r.photoIds} />
            </Space>
          </List.Item>
        )}
      />
    </Card>
  )
}

function Refunds() {
  const { data } = useQuery({ queryKey: ['me', 'refunds'], queryFn: () => api<Refund[]>('/me/refunds') })
  if (!data?.length) return null
  return (
    <Card title="Khoản được hoàn">
      <Table rowKey="id" size="small" pagination={false} dataSource={data}
        columns={[
          { title: 'Loại', dataIndex: 'kind', render: (k: string) => REFUND_KIND[k] ?? k },
          { title: 'Số tiền', dataIndex: 'amount', align: 'right', render: formatVnd },
          { title: 'Lý do', dataIndex: 'reason' },
          { title: 'Trạng thái', dataIndex: 'refundedAt', render: (d: string | null) => (d ? <Tag color="green">Đã hoàn {fmtDate(d)}</Tag> : <Tag color="orange">Chờ kế toán chuyển</Tag>) },
        ]} />
    </Card>
  )
}
