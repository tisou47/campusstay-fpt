import { useQuery } from '@tanstack/react-query'
import { Alert, Button, Space, Tag, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import type { StaffingBoard, StaffPerson } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { StaffingDrawer } from '../components/StaffingDrawer'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { shiftsOn, shiftText, WEEKDAYS, weekLabel, weeksFrom } from '../lib/staffing'

const GAP = { NO_STAFF: 'chưa có ai được gán', NO_SHIFT: 'có người nhưng cả tuần không ai có ca trực' }

/** Who looks after which building, and when they are on duty (spec nhan-vien-theo-khu 5.1, 5.2). */
export function StaffingPage() {
  const [week, setWeek] = useState<string>()
  const [open, setOpen] = useState<number | null>(null)
  const manager = useHasRole('DORM_MANAGER', 'SUPER_ADMIN')
  const board = useQuery({
    queryKey: ['staffing', 'board', week ?? 'this'],
    queryFn: () => api<StaffingBoard>(week ? `/admin/staffing?week=${week}` : '/admin/staffing'),
  })
  // From the week asked for, not the one loaded: a click while it loads still moves one week.
  const shown = week ?? board.data?.week

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Nhân viên và lịch trực" extra={
        <Space wrap>
          <Button disabled={!shown} onClick={() => setWeek(weeksFrom(shown!, -1))}>Tuần trước</Button>
          <Button onClick={() => setWeek(undefined)}>Tuần này</Button>
          <Button disabled={!shown} onClick={() => setWeek(weeksFrom(shown!, 1))}>Tuần sau</Button>
        </Space>
      } />
      <QueryState query={board} errorText="Không tải được lịch trực.">
        {(data) => (
          <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
            <Typography.Text strong>Tuần {weekLabel(data.week)}</Typography.Text>
            {data.gaps.length > 0 && (
              <Alert type="warning" showIcon title="Có tòa thiếu người trực" description={
                <ul style={{ margin: 0, paddingLeft: 18 }}>
                  {data.gaps.map((g) => <li key={g.buildingId}>Tòa {g.buildingCode}: {GAP[g.kind]}.</li>)}
                </ul>
              } />
            )}
            {manager && !data.editable && <Typography.Text type="secondary">Tuần đã qua, chỉ xem được.</Typography.Text>}
            <DataTable<StaffPerson>
              rowKey="id"
              dataSource={data.people}
              pagination={false}
              scroll={{ x: 'max-content' }}
              locale={{ emptyText: 'Chưa có cán bộ hay quản lý KTX nào.' }}
              onRow={(p) => ({ onClick: () => setOpen(p.id), style: { cursor: 'pointer' } })}
              columns={[
                {
                  title: 'Người', key: 'person', width: 190,
                  render: (_: unknown, p) => (
                    <Space orientation="vertical" size={2}>
                      <Button type="link" data-testid={`person-${p.id}`} style={{ padding: 0, height: 'auto', whiteSpace: 'normal', textAlign: 'left' }}
                        onClick={(e) => { e.stopPropagation(); setOpen(p.id) }}>{p.fullName ?? p.email}</Button>
                      {p.fullName && <Typography.Text type="secondary" style={{ overflowWrap: 'anywhere' }}>{p.email}</Typography.Text>}
                      <Space size={4} wrap>
                        {p.onDuty && <Tag color="green">Đang trực</Tag>}
                        {p.custom && <Tag color="blue">Tuần sửa riêng</Tag>}
                      </Space>
                    </Space>
                  ),
                },
                { title: 'Tòa', key: 'buildings', render: (_: unknown, p) => p.buildings.map((b) => b.code).join(', ') || '—' },
                { title: 'Phiếu', dataIndex: 'heldTickets' },
                ...WEEKDAYS.map((label, i) => ({
                  title: label, key: `d${i + 1}`,
                  render: (_: unknown, p: StaffPerson) => {
                    const s = shiftsOn(p.shifts, i + 1)
                    return s.length ? s.map((x) => <div key={x.startsAt} style={{ whiteSpace: 'nowrap' }}>{shiftText(x)}</div>) : '—'
                  },
                })),
              ]}
            />
            {/* Found by id, so a reload shows the new numbers while what is being typed stays. */}
            <StaffingDrawer key={open ?? 'none'} person={data.people.find((p) => p.id === open) ?? null} week={data.week}
              editable={data.editable} people={data.people} onClose={() => setOpen(null)} />
          </Space>
        )}
      </QueryState>
    </Space>
  )
}
