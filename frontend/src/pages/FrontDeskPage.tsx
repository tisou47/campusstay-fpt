import { useQuery } from '@tanstack/react-query'
import { Button, Input, Space, Table, Tabs, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import { BOOKING_STATUS, type Booking, type BookingStatus, type UpcomingNoShow } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { CheckInModal, CheckOutModal } from '../components/StayModals'
import { fmtDate } from './TermsPage'

/** "Quầy KTX": find a student's booking and check them in or out; forced check-outs; coming no-shows. */
export function FrontDeskPage() {
  const [params] = useSearchParams()
  return (
    <>
      <Typography.Title level={3} style={{ marginTop: 0 }}>Quầy KTX</Typography.Title>
      <Tabs
        defaultActiveKey={params.get('tab') ?? 'search'}
        items={[
          { key: 'search', label: 'Tra cứu', children: <SearchTab /> },
          { key: 'forced', label: 'Cần check-out bắt buộc', children: <ForcedTab /> },
          { key: 'no-show', label: 'Sắp no-show', children: <NoShowTab /> },
        ]}
      />
    </>
  )
}

const baseColumns = [
  { title: 'MSSV', dataIndex: 'studentCode' },
  { title: 'Họ tên', dataIndex: 'fullName' },
  { title: 'Kỳ', dataIndex: 'termName' },
  { title: 'Phòng / giường', key: 'bed', render: (_: unknown, b: Booking) => `${b.buildingCode}-${b.roomNumber} / ${b.bedLabel}` },
  { title: 'Loại phòng', dataIndex: 'roomTypeName' },
  { title: 'Trạng thái', dataIndex: 'status', render: (s: BookingStatus) => <Tag color={BOOKING_STATUS[s].color}>{BOOKING_STATUS[s].label}</Tag> },
]

function useActions() {
  const canAct = useHasRole('DORM_STAFF', 'DORM_MANAGER')
  const [checkingIn, setCheckingIn] = useState<Booking | null>(null)
  const [checkingOut, setCheckingOut] = useState<Booking | null>(null)
  const column = {
    title: '',
    key: 'actions',
    render: (_: unknown, b: Booking) =>
      canAct && (
        <Space>
          {b.status === 'ASSIGNED' && b.academicStatus === 'ACTIVE' && <Button size="small" type="primary" onClick={() => setCheckingIn(b)}>Check-in</Button>}
          {(b.status === 'CHECKED_IN' || b.status === 'OVERSTAY' || (b.status === 'ASSIGNED' && b.academicStatus !== 'ACTIVE')) && (
            <Button size="small" onClick={() => setCheckingOut(b)}>Check-out</Button>
          )}
        </Space>
      ),
  }
  const modals = (
    <>
      <CheckInModal booking={checkingIn} onClose={() => setCheckingIn(null)} />
      <CheckOutModal booking={checkingOut} onClose={() => setCheckingOut(null)} />
    </>
  )
  return { column, modals }
}

function SearchTab() {
  const [q, setQ] = useState('')
  const { column, modals } = useActions()
  const { data, isFetching } = useQuery({
    queryKey: ['stays', 'front-desk', q],
    queryFn: () => api<Booking[]>(`/admin/front-desk?q=${encodeURIComponent(q)}`),
    enabled: q.trim().length >= 2,
  })
  return (
    <>
      <Input.Search allowClear enterButton="Tìm" placeholder="MSSV hoặc họ tên (ít nhất 2 ký tự)" style={{ maxWidth: 420, marginBottom: 16 }} onSearch={setQ} />
      <Table rowKey="id" size="small" loading={isFetching} dataSource={q.trim().length >= 2 ? data : []} pagination={false}
        columns={[...baseColumns, { title: 'Bắt đầu kỳ', dataIndex: 'startDate', render: fmtDate }, column]} />
      {modals}
    </>
  )
}

function ForcedTab() {
  const { column, modals } = useActions()
  const { data, isLoading } = useQuery({ queryKey: ['stays', 'forced'], queryFn: () => api<Booking[]>('/admin/forced-checkouts') })
  return (
    <>
      <Typography.Paragraph type="secondary">Sinh viên bảo lưu hoặc thôi học nhưng vẫn còn giữ giường.</Typography.Paragraph>
      <Table rowKey="id" size="small" loading={isLoading} dataSource={data} pagination={false}
        columns={[...baseColumns, {
          title: 'Tình trạng học', dataIndex: 'academicStatus',
          render: (s: string) => <Tag color="red">{s === 'RESERVED' ? 'Bảo lưu' : 'Thôi học'}</Tag>,
        }, column]} />
      {modals}
    </>
  )
}

function NoShowTab() {
  const { column, modals } = useActions()
  const { data, isLoading } = useQuery({ queryKey: ['stays', 'no-show'], queryFn: () => api<UpcomingNoShow[]>('/admin/upcoming-no-shows') })
  return (
    <>
      <Typography.Paragraph type="secondary">Sinh viên đã được xếp phòng nhưng chưa nhận phòng. Qua hạn chót, booking tự thành “Không đến”.</Typography.Paragraph>
      <Table rowKey="id" size="small" loading={isLoading} dataSource={data?.map((r) => ({ ...r.booking, deadline: r.deadline }))}
        pagination={false} columns={[...baseColumns, { title: 'Hạn chót nhận phòng', dataIndex: 'deadline', render: fmtDate }, column]} />
      {modals}
    </>
  )
}
