import { useQuery } from '@tanstack/react-query'
import { Alert, Card, Col, Descriptions, Empty, Row, Space, Typography } from 'antd'
import { api } from '../../api/client'
import type { MyRoom } from '../../api/types'

/** "Phòng của tôi": building, room, bed and roommates (name, MSSV, cohort, major only). */
export function MyRoomPage() {
  const { data, isLoading } = useQuery({ queryKey: ['me', 'room'], queryFn: () => api<MyRoom>('/me/room') })
  if (isLoading || !data) return <Card loading />
  if (data.status === 'NONE') return <Card><Empty description="Bạn chưa có phòng trong kỳ nào" /></Card>
  if (data.status === 'WAITING')
    return (
      <Card title={`Kỳ ${data.termName}`}>
        <Alert type="info" showIcon title="Đang chờ xếp phòng" description="Bạn đã thanh toán. Ban quản lý sẽ xếp phòng và gửi email cho bạn." />
      </Card>
    )
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card title={`Phòng của tôi — kỳ ${data.termName}`}>
        <Descriptions column={1} size="small" bordered>
          <Descriptions.Item label="Tòa">{data.buildingName}</Descriptions.Item>
          <Descriptions.Item label="Phòng">
            {data.roomNumber} (tầng {data.floor}, {data.roomTypeName})
          </Descriptions.Item>
          <Descriptions.Item label="Giường">{data.bedLabel}</Descriptions.Item>
        </Descriptions>
      </Card>
      <Card title={`Bạn cùng phòng (${data.roommates.length})`}>
        {data.roommates.length === 0 && <Typography.Text type="secondary">Hiện chưa có ai.</Typography.Text>}
        <Row gutter={[12, 12]}>
          {data.roommates.map((m) => (
            <Col xs={24} sm={12} key={m.studentCode}>
              <Card size="small">
                <Typography.Text strong>{m.fullName}</Typography.Text>
                <br />
                <Typography.Text type="secondary">
                  {m.studentCode} · Khóa {m.cohort} · Ngành {m.major}
                </Typography.Text>
              </Card>
            </Col>
          ))}
        </Row>
      </Card>
    </Space>
  )
}
