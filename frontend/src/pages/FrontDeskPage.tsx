import { useQuery } from '@tanstack/react-query'
import { Button, Input, Space, Tabs, Typography } from 'antd'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import { BOOKING_STATUS, type Booking, type BookingStatus, type LateCheckIn, type UpcomingNoShow } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { DamageDrawer } from '../components/DamageDrawer'
import { LateRequestModal } from '../components/LateRequestModal'
import { CheckInModal, CheckOutModal, useBusinessDay } from '../components/StayModals'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { bookingStatusTone } from '../lib/tasks'
import { FamilyDayDeskTab } from './FamilyDayDeskTab'
import { LateCheckInTab } from './LateCheckInTab'
import { fmtDate } from './TermsPage'

/** "Quầy KTX": find a student's booking and check them in or out; forced check-outs; coming no-shows. */
export function FrontDeskPage() {
  const [params] = useSearchParams()
  const canSeeLate = useHasRole('DORM_STAFF', 'DORM_MANAGER')
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <PageHeader title="Quầy KTX" />
      <Tabs
        defaultActiveKey={params.get('tab') ?? 'search'}
        items={[
          { key: 'search', label: 'Tra cứu', children: <SearchTab /> },
          { key: 'forced', label: 'Cần check-out bắt buộc', children: <ForcedTab /> },
          { key: 'no-show', label: 'Sắp no-show', children: <NoShowTab /> },
          ...(canSeeLate ? [
            { key: 'late', label: 'Nhận phòng muộn', children: <LateCheckInTab /> },
            { key: 'family-day', label: 'Ngày gia đình', children: <FamilyDayDeskTab /> },
          ] : []),
        ]}
      />
    </Space>
  )
}

const baseColumns = [
  { title: 'MSSV', dataIndex: 'studentCode', width: 110 },
  { title: 'Họ tên', dataIndex: 'fullName', width: 200, ellipsis: true },
  { title: 'Kỳ', dataIndex: 'termName', width: 110 },
  // Room, bed and room type in one cell so the table fits a 1366px laptop (DESIGN.md 6).
  {
    title: 'Phòng / giường', key: 'bed', ellipsis: true,
    render: (_: unknown, b: Booking) => (
      <span title={`${b.buildingCode}-${b.roomNumber} / ${b.bedLabel} · ${b.roomTypeName}`}>
        {b.buildingCode}-{b.roomNumber} / {b.bedLabel}<Typography.Text type="secondary"> · {b.roomTypeName}</Typography.Text>
      </span>
    ),
  },
  // 190: the longest label, "Đã xếp, chưa nhận phòng", is 173px on one line and spilled into "Bắt đầu kỳ" at 130.
  { title: 'Trạng thái', dataIndex: 'status', width: 190, render: (s: BookingStatus) => <StatusTag tone={bookingStatusTone(s)}>{BOOKING_STATUS[s].label}</StatusTag> },
]

function useActions() {
  const canAct = useHasRole('DORM_STAFF', 'DORM_MANAGER')
  const manager = useHasRole('DORM_MANAGER')
  const [checkingIn, setCheckingIn] = useState<Booking | null>(null)
  const [damage, setDamage] = useState<number | null>(null)
  const [checkingOut, setCheckingOut] = useState<Booking | null>(null)
  const column = {
    title: '',
    key: 'actions',
    width: 120, // fixed, so "Phòng / giường" gets the rest and the room type shows (review PR 1)
    render: (_: unknown, b: Booking) =>
      canAct && (
        <Space>
          {b.status === 'ASSIGNED' && b.academicStatus === 'ACTIVE' && <Button size="small" type="primary" onClick={() => setCheckingIn(b)}>Check-in</Button>}
          {(b.status === 'CHECKED_IN' || b.status === 'OVERSTAY' || (b.status === 'ASSIGNED' && b.academicStatus !== 'ACTIVE')) && (
            <Button size="small" onClick={() => setCheckingOut(b)}>Check-out</Button>
          )}
          {/* Dòng 71: changing the door code closes the room-check task and its button; the desk still reaches the charges. */}
          {manager && b.status === 'CHECKOUT_REVIEW' && <Button size="small" onClick={() => setDamage(b.id)}>Bồi thường</Button>}
        </Space>
      ),
  }
  const modals = (
    <>
      <CheckInModal booking={checkingIn} onClose={() => setCheckingIn(null)} />
      <CheckOutModal booking={checkingOut} onClose={() => setCheckingOut(null)} />
      <DamageDrawer bookingId={damage} onClose={() => setDamage(null)} />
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
      <DataTable<Booking> rowKey="id" size="small" loading={isFetching} dataSource={q.trim().length >= 2 ? data : []} pagination={false}
        locale={{ emptyText: q.trim().length >= 2 ? 'Không tìm thấy sinh viên nào đang giữ giường.' : 'Nhập MSSV hoặc họ tên để tìm.' }}
        columns={[...baseColumns, { title: 'Bắt đầu kỳ', dataIndex: 'startDate', width: 110, render: fmtDate }, column]} />
      {modals}
    </>
  )
}

function ForcedTab() {
  const { column, modals } = useActions()
  const today = useBusinessDay()
  const forced = useQuery({ queryKey: ['stays', 'forced'], queryFn: () => api<Booking[]>('/admin/forced-checkouts') })
  return (
    <>
      <Typography.Paragraph type="secondary">Sinh viên bảo lưu, thôi học hoặc quá hạn rời theo quyết định nhưng vẫn còn giữ giường.</Typography.Paragraph>
      <QueryState query={forced} errorText="Không tải được danh sách cần check-out bắt buộc.">
        {(data) => (
          <DataTable<Booking> rowKey="id" size="small" dataSource={data} pagination={false}
            locale={{ emptyText: 'Không có sinh viên nào phải rời mà còn giữ giường.' }}
            columns={[...baseColumns, {
              title: 'Vì sao', key: 'why', width: 165,
              render: (_: unknown, b) => (
                <Space wrap>
                  {b.academicStatus !== 'ACTIVE' && (
                    <StatusTag tone={b.academicStatus === 'RESERVED' ? 'warning' : 'error'}>{b.academicStatus === 'RESERVED' ? 'Bảo lưu' : 'Thôi học'}</StatusTag>
                  )}
                  {b.leaveBy && today && b.leaveBy < today && <StatusTag tone="error">Quá hạn rời {fmtDate(b.leaveBy)}</StatusTag>}
                </Space>
              ),
            }, column]} />
        )}
      </QueryState>
      {modals}
    </>
  )
}

function NoShowTab() {
  const { column, modals } = useActions()
  const canAct = useHasRole('DORM_STAFF', 'DORM_MANAGER')
  const [requesting, setRequesting] = useState<{ bookingId: number; lateCheckIn: LateCheckIn } | null>(null)
  const noShow = useQuery({ queryKey: ['stays', 'no-show'], queryFn: () => api<UpcomingNoShow[]>('/admin/upcoming-no-shows') })
  return (
    <>
      <Typography.Paragraph type="secondary">Sinh viên đã được xếp phòng nhưng chưa nhận phòng. Qua hạn chót, booking tự thành “Không đến”.</Typography.Paragraph>
      <QueryState query={noShow} errorText="Không tải được danh sách sắp no-show.">
        {(data) => (
          <DataTable<Booking & { deadline: string; lateCheckIn: LateCheckIn | null }> rowKey="id" size="small"
            dataSource={data.map((r) => ({ ...r.booking, deadline: r.deadline, lateCheckIn: r.lateCheckIn ?? null }))}
            locale={{ emptyText: 'Không có sinh viên nào sắp quá hạn nhận phòng.' }}
            pagination={false} columns={[...baseColumns, { title: 'Hạn chót nhận phòng', dataIndex: 'deadline', width: 140, render: fmtDate }, {
              title: 'Đến muộn', key: 'late', width: 170,
              render: (_: unknown, b) => b.lateCheckIn?.status === 'PENDING'
                ? <StatusTag tone="warning">Chờ duyệt đến muộn</StatusTag>
                : b.lateCheckIn?.canRequest && canAct
                  ? <Button size="small" onClick={() => setRequesting({ bookingId: b.id, lateCheckIn: b.lateCheckIn! })}>Ghi đơn xin muộn</Button>
                  : null,
            }, column]} />
        )}
      </QueryState>
      {modals}
      <LateRequestModal target={requesting} path="/admin/late-checkins" onClose={() => setRequesting(null)} />
    </>
  )
}
