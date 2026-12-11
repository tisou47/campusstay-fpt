import { useQuery } from '@tanstack/react-query'
import { Button, Card, Checkbox, Select, Space, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import type { StaffTask, TaskType } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { DamageDrawer } from '../components/DamageDrawer'
import { DoorCodeModal } from '../components/DoorCodeModal'
import { RoomCheckDrawer } from '../components/RoomCheckDrawer'
import { taskTypeLabel, vnTime } from '../lib/tasks'
import { useCatalogs } from './RoomFormModal'

const TYPES: TaskType[] = ['ROOM_CHECK', 'DOOR_CODE', 'DISPUTE', 'OVERSTAY_CONTACT']

function progress(t: StaffTask) {
  if (t.type !== 'ROOM_CHECK') return null
  return (
    <Space size={4}>
      <Tag color={t.inspectedAt ? 'green' : undefined}>{t.inspectedAt ? 'Đã kiểm tra' : 'Chưa kiểm tra'}</Tag>
      <Tag color={t.doorCodeChangedAt ? 'green' : undefined}>{t.doorCodeChangedAt ? 'Đã đổi mã' : 'Chưa đổi mã'}</Tag>
    </Space>
  )
}

/** Slice 13 spec 7: open tasks of the dorm staff; overdue ones in red; a row opens the screen that does it. */
export function TasksPage() {
  const { buildings } = useCatalogs()
  const [search, setSearch] = useSearchParams()
  const [buildingId, setBuildingId] = useState<number>()
  const [type, setType] = useState<TaskType | undefined>((search.get('type') as TaskType | null) ?? undefined)
  const [checking, setChecking] = useState<StaffTask | null>(null)
  const [coding, setCoding] = useState<StaffTask | null>(null)
  const [damage, setDamage] = useState<number | null>(null)
  const manager = useHasRole('DORM_MANAGER')
  const overdue = search.get('overdue') === 'true'

  // Done ROOM_CHECKs still lead the manager to a check-out awaiting the student (split edits, slice 14).
  const [status, setStatus] = useState<'OPEN' | 'DONE'>('OPEN')
  const params = new URLSearchParams({ status })
  if (buildingId) params.set('buildingId', String(buildingId))
  if (type) params.set('type', type)
  if (overdue) params.set('overdue', 'true')
  const { data, isLoading } = useQuery({
    queryKey: ['tasks', params.toString()],
    queryFn: () => api<StaffTask[]>(`/admin/tasks?${params}`),
  })
  const open = (t: StaffTask) => {
    // OVERSTAY_CONTACT opens nothing: call the student; the task ends when they check out.
    if (t.type === 'DISPUTE') setDamage(t.bookingId)
    else if (t.type === 'ROOM_CHECK' && t.bookingId) setChecking(t)
    else if (t.type === 'DOOR_CODE') setCoding(t)
  }

  return (
    <Card title="Việc cần làm">
      <Space wrap style={{ marginBottom: 16 }}>
        <Select allowClear placeholder="Tòa" style={{ width: 160 }} value={buildingId} onChange={setBuildingId}
          options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
        <Select allowClear placeholder="Loại việc" style={{ width: 260 }} value={type} onChange={setType}
          options={TYPES.map((t) => ({ value: t, label: taskTypeLabel(t) }))} />
        <Select aria-label="Trạng thái việc" style={{ width: 140 }} value={status} onChange={setStatus}
          options={[{ value: 'OPEN', label: 'Đang mở' }, { value: 'DONE', label: 'Đã xong' }]} />
        <Checkbox checked={overdue} onChange={(e) => setSearch(e.target.checked ? { overdue: 'true' } : {})}>Chỉ việc quá hạn</Checkbox>
      </Space>
      <Table<StaffTask>
        rowKey="id"
        loading={isLoading}
        dataSource={data}
        pagination={false}
        onRow={(t) => ({ onClick: () => open(t), style: { cursor: 'pointer' } })}
        columns={[
          { title: 'Loại', dataIndex: 'type', render: taskTypeLabel },
          { title: 'Phòng', dataIndex: 'roomLabel' },
          { title: 'Sinh viên', key: 'student', render: (_: unknown, t) => (t.studentCode ? `${t.studentCode} — ${t.fullName}` : '—') },
          {
            title: 'Hạn',
            dataIndex: 'dueAt',
            render: (d: string, t) => (t.overdue ? <Typography.Text type="danger">{vnTime(d)} (quá hạn)</Typography.Text> : vnTime(d)),
          },
          { title: 'Tiến độ', key: 'progress', render: (_: unknown, t) => progress(t) },
          {
            key: 'damage',
            render: (_: unknown, t) => manager && t.type === 'ROOM_CHECK' && t.inspectedAt && t.bookingId && (
              <Button size="small" onClick={(e) => { e.stopPropagation(); setDamage(t.bookingId) }}>Bồi thường</Button>
            ),
          },
        ]}
      />
      <RoomCheckDrawer bookingId={checking?.bookingId ?? null} room={checking && { id: checking.roomId, label: checking.roomLabel }}
        onClose={() => setChecking(null)} />
      <DoorCodeModal room={coding && { id: coding.roomId, label: coding.roomLabel }} onClose={() => setCoding(null)} />
      <DamageDrawer bookingId={damage} onClose={() => setDamage(null)} />
    </Card>
  )
}
