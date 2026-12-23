import { useQuery } from '@tanstack/react-query'
import { Alert, Button, Card, Col, Descriptions, Empty, Flex, List, Row, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../../api/client'
import { BOOKING_STATUS, CONDITION, REFUND_KIND, type InspectionRecord, type LateCheckIn, type MyRoom, type MyStay, type Refund } from '../../api/types'
import { LateRequestModal } from '../../components/LateRequestModal'
import { PhotoThumbs } from '../../components/PhotoThumbs'
import { PageHeader } from '../../components/ui/PageHeader'
import { LoadError, QueryState } from '../../components/ui/QueryState'
import { StatusTag, toneFor } from '../../components/ui/StatusTag'
import { formatVnd } from '../../lib/format'
import { bookingStatusLabel } from '../../lib/tasks'
import { mustLeave, mustLeaveText, TERMINATION_REASON } from '../../lib/termination'
import { fmtDate, fmtDateTime } from '../TermsPage'
import { FamilyDayCard } from './FamilyDayCard'
import { MaintenanceCard } from './MaintenanceCard'
import { RoomChangeCard } from './RoomChangeCard'

/**
 * "Phòng của tôi": room, roommates, check-in state, transfer history, inspection records with photos, refunds.
 * Lát 29: history and refunds are lists, not tables, so they read on a phone; each part loads and fails on its own.
 */
export function MyRoomPage() {
  const query = useQuery({ queryKey: ['me', 'room'], queryFn: () => api<MyRoom>('/me/room') })
  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      <PageHeader title="Phòng của tôi" />
      <LeaveNotice />
      <LateCheckInCards />
      <QueryState query={query} errorText="Không tải được thông tin phòng.">
        {(data) => (
          <Space orientation="vertical" size={20} style={{ width: '100%' }}>
            <RoomCard room={data} />
            {data.history.length > 1 && (
              <Card title="Lịch sử đổi phòng trong kỳ">
                <List size="small" dataSource={data.history}
                  renderItem={(h) => (
                    <List.Item key={h.bookingId} style={{ display: 'block', paddingInline: 0 }}>
                      <Flex justify="space-between" gap={8} wrap>
                        <Typography.Text strong>{h.room}</Typography.Text>
                        <StatusTag tone={toneFor(BOOKING_STATUS[h.status as keyof typeof BOOKING_STATUS].color)}>
                          {BOOKING_STATUS[h.status as keyof typeof BOOKING_STATUS].label}
                        </StatusTag>
                      </Flex>
                      <Typography.Text type="secondary" style={{ fontSize: 13 }}>
                        {fmtDate(h.checkInDate)} → {fmtDate(h.checkOutDate)}{h.note ? ` · ${h.note}` : ''}
                      </Typography.Text>
                    </List.Item>
                  )} />
              </Card>
            )}
          </Space>
        )}
      </QueryState>
      <RoomChangeCard living={query.data?.status === 'ALLOCATED' && query.data.bookingStatus === 'CHECKED_IN'} />
      <MaintenanceCard living={query.data?.status === 'ALLOCATED' && ['CHECKED_IN', 'OVERSTAY'].includes(query.data.bookingStatus ?? '')} />
      <FamilyDayCard />
      <Records />
      <Refunds />
    </Space>
  )
}

/** A decision to leave the dorm. Failing to load it is said out loud: missing it costs the student. */
function LeaveNotice() {
  const stays = useQuery({ queryKey: ['me', 'stays'], queryFn: () => api<MyStay[]>('/me/stays') })
  if (!stays.data) {
    return stays.isError
      ? <LoadError text="Không kiểm tra được quyết định rời ký túc xá." onRetry={() => stays.refetch()} retrying={stays.isFetching} /> : null
  }
  const leave = mustLeave(stays.data)
  if (!leave) return null
  return (
    <Alert type={leave.overdue ? 'error' : 'warning'} showIcon title={mustLeaveText(leave)}
      description={(
        <>
          <div>Lý do: {TERMINATION_REASON[leave.reason]}</div>
          <div style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{leave.note}</div>
          <div>Trả phòng trên app hoặc tại quầy KTX.</div>
        </>
      )} />
  )
}

function RoomCard({ room }: { room: MyRoom }) {
  if (room.status === 'NONE') return <Card><Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Bạn chưa có phòng trong kỳ nào. Khi đợt đăng ký mở, hãy vào Đăng ký phòng." /></Card>
  if (room.status === 'WAITING')
    return (
      <Card title={`Kỳ ${room.termName}`}>
        <Alert type="info" showIcon title="Đang chờ xếp phòng" description="Bạn đã thanh toán. Ban quản lý sẽ xếp phòng và gửi email cho bạn." />
      </Card>
    )
  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      <Card title={`Kỳ ${room.termName}`}>
        <Descriptions column={1} size="small">
          <Descriptions.Item label="Tòa">{room.buildingName}</Descriptions.Item>
          <Descriptions.Item label="Phòng">{room.roomNumber} (tầng {room.floor}, {room.roomTypeName})</Descriptions.Item>
          <Descriptions.Item label="Giường">{room.bedLabel}</Descriptions.Item>
          <Descriptions.Item label="Nhận phòng">
            {room.bookingStatus === 'CHECKED_IN'
              ? <StatusTag tone="success">Đã nhận phòng ngày {fmtDate(room.checkInDate)}</StatusTag>
              : room.bookingStatus === 'ASSIGNED'
                // A long sentence, not a tag: a tag does not wrap and would widen a phone screen.
                ? <Typography.Text>Chưa nhận phòng: mang CCCD hoặc thẻ sinh viên tới quầy KTX.</Typography.Text>
                : <StatusTag tone={room.bookingStatus === 'OVERSTAY' ? 'error' : 'warning'}>{bookingStatusLabel(room.bookingStatus ?? '')}</StatusTag>}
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
    </Space>
  )
}

function Records() {
  const query = useQuery({ queryKey: ['me', 'inspections'], queryFn: () => api<InspectionRecord[]>('/me/inspections') })
  // No records yet is the usual case before check-in: the part stays hidden. A failure still shows.
  if (query.data?.length === 0) return null
  return (
    <Card title="Biên bản tài sản">
      <QueryState query={query} errorText="Không tải được biên bản tài sản.">
        {(data) => (
          <List
            dataSource={data}
            renderItem={(r) => (
              <List.Item key={r.id}>
                <Space orientation="vertical" style={{ width: '100%' }}>
                  <Typography.Text strong>{r.kind === 'CHECK_IN' ? 'Biên bản nhận phòng' : 'Biên bản trả phòng'} — {fmtDateTime(r.createdAt)}</Typography.Text>
                  <Space wrap>
                    {r.items.map((i) => (
                      <StatusTag key={i.code} tone={toneFor(CONDITION[i.condition].color)}>{i.name}: {CONDITION[i.condition].label}{i.note ? ` (${i.note})` : ''}</StatusTag>
                    ))}
                  </Space>
                  {r.note && <Typography.Text type="secondary">{r.note}</Typography.Text>}
                  <PhotoThumbs ids={r.photoIds} />
                </Space>
              </List.Item>
            )}
          />
        )}
      </QueryState>
    </Card>
  )
}

function Refunds() {
  const query = useQuery({ queryKey: ['me', 'refunds'], queryFn: () => api<Refund[]>('/me/refunds') })
  if (query.data?.length === 0) return null
  return (
    <Card title="Khoản được hoàn">
      <QueryState query={query} errorText="Không tải được khoản được hoàn.">
        {(data) => (
          <List size="small" dataSource={data}
            renderItem={(r) => (
              <List.Item key={r.id} style={{ display: 'block', paddingInline: 0 }}>
                <Flex justify="space-between" gap={8} wrap>
                  <Typography.Text strong style={{ fontVariantNumeric: 'tabular-nums' }}>{formatVnd(r.amount)}</Typography.Text>
                  {r.refundedAt
                    ? <StatusTag tone="success">Đã hoàn {fmtDate(r.refundedAt)}</StatusTag>
                    : <StatusTag tone="warning">Chờ quản lý KTX chuyển</StatusTag>}
                </Flex>
                <Typography.Text type="secondary" style={{ fontSize: 13 }}>
                  {REFUND_KIND[r.kind] ?? r.kind}{r.reason ? ` · ${r.reason}` : ''}
                </Typography.Text>
              </List.Item>
            )} />
        )}
      </QueryState>
    </Card>
  )
}

/** One card per bed not yet checked in (two when a student renews before moving in). */
function LateCheckInCards() {
  const stays = useQuery({ queryKey: ['me', 'stays'], queryFn: () => api<MyStay[]>('/me/stays') })
  // Fields missing from an older server: nothing to show.
  return stays.data?.filter((s) => s.status === 'ASSIGNED' && s.checkInDeadline).map((s) => <LateCheckInCard key={s.bookingId} stay={s} />)
}

/** The check-in deadline, the late check-in request and its outcome. */
function LateCheckInCard({ stay }: { stay: MyStay }) {
  const [requesting, setRequesting] = useState<{ bookingId: number; lateCheckIn: LateCheckIn } | null>(null)
  const late = stay.lateCheckIn
  return (
    <Card title={`Nhận phòng kỳ ${stay.termName}`}>
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Typography.Text strong>Hạn nhận phòng: {fmtDate(stay.checkInDeadline)}</Typography.Text>
        {late?.status === 'PENDING' && <Alert type="info" showIcon title={`Đang chờ duyệt, xin đến ngày ${fmtDate(late.requestedOn)}`}
          description="Giường được giữ tới hết ngày bạn xin trong lúc chờ quản lý KTX duyệt." />}
        {late?.status === 'APPROVED' && <Alert type="success" showIcon title={`Được nhận phòng muộn tới hết ngày ${fmtDate(late.approvedOn)}`} />}
        {late?.status === 'REJECTED' && <Alert type="warning" showIcon title="Đơn xin nhận phòng muộn bị từ chối"
          description={<span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>Lý do: {late.decisionNote}</span>} />}
        {late?.canRequest && (
          <>
            <Typography.Text type="secondary">Không đến kịp? Bạn có thể xin nhận phòng muộn, mỗi kỳ một lần.</Typography.Text>
            <Button onClick={() => setRequesting({ bookingId: stay.bookingId, lateCheckIn: late })}>Xin nhận phòng muộn</Button>
          </>
        )}
      </Space>
      <LateRequestModal target={requesting} path="/me/late-checkin" onClose={() => setRequesting(null)} />
    </Card>
  )
}
