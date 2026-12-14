import { useQuery } from '@tanstack/react-query'
import { Button, Checkbox, Select, Space, Typography } from 'antd'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import type { StaffTask, TaskType } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { DamageDrawer } from '../components/DamageDrawer'
import { DoorCodeModal } from '../components/DoorCodeModal'
import { RoomCheckDrawer } from '../components/RoomCheckDrawer'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { taskTypeLabel, vnTime } from '../lib/tasks'
import { useCatalogs } from './RoomFormModal'

const TYPES: TaskType[] = ['ROOM_CHECK', 'DOOR_CODE', 'DISPUTE', 'OVERSTAY_CONTACT']

function progress(t: StaffTask, manager: boolean) {
  // BR-BT-04: only a manager decides a dispute; the desk sees it and knows it waits on them (dòng 72).
  if (t.type === 'DISPUTE' && !manager && t.status === 'OPEN') return <StatusTag tone="warning">Chờ quản lý</StatusTag>
  if (t.type !== 'ROOM_CHECK') return null
  return (
    <Space size={4} wrap>
      <StatusTag tone={t.inspectedAt ? 'success' : 'neutral'}>{t.inspectedAt ? 'Đã kiểm tra' : 'Chưa kiểm tra'}</StatusTag>
      <StatusTag tone={t.doorCodeChangedAt ? 'success' : 'neutral'}>{t.doorCodeChangedAt ? 'Đã đổi mã' : 'Chưa đổi mã'}</StatusTag>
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
  const tasks = useQuery({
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
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Việc cần làm" />
      <Space wrap>
        <Select allowClear placeholder="Tòa" aria-label="Tòa" style={{ width: 160 }} value={buildingId} onChange={setBuildingId}
          options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
        <Select allowClear placeholder="Loại việc" aria-label="Loại việc" style={{ width: 260 }} value={type} onChange={setType}
          options={TYPES.map((t) => ({ value: t, label: taskTypeLabel(t) }))} />
        <Select aria-label="Trạng thái việc" style={{ width: 140 }} value={status} onChange={setStatus}
          options={[{ value: 'OPEN', label: 'Đang mở' }, { value: 'DONE', label: 'Đã xong' }]} />
        <Checkbox checked={overdue} onChange={(e) => setSearch(e.target.checked ? { overdue: 'true' } : {})}>Chỉ việc quá hạn</Checkbox>
      </Space>
      <QueryState query={tasks} errorText="Không tải được danh sách việc.">
        {(data) => (
      <DataTable<StaffTask>
        rowKey="id"
        dataSource={data}
        locale={{ emptyText: status === 'OPEN' ? 'Không còn việc nào đang mở.' : 'Chưa có việc nào xong.' }}
        pagination={false}
        onRow={(t) => ({ onClick: () => open(t), style: { cursor: 'pointer' } })}
        columns={[
          // The type is a button too, so a keyboard opens the row's screen.
          {
            title: 'Loại', dataIndex: 'type',
            render: (type: string, t) => (t.type === 'OVERSTAY_CONTACT' ? taskTypeLabel(type)
              : <Button type="link" style={{ padding: 0, height: 'auto', whiteSpace: 'normal', textAlign: 'left' }} onClick={(e) => { e.stopPropagation(); open(t) }}>{taskTypeLabel(type)}</Button>),
          },
          { title: 'Phòng', dataIndex: 'roomLabel' },
          { title: 'Sinh viên', key: 'student', ellipsis: true, render: (_: unknown, t) => (t.studentCode ? `${t.studentCode} — ${t.fullName}` : '—') },
          {
            title: 'Hạn',
            dataIndex: 'dueAt',
            render: (d: string, t) => (t.overdue ? <Typography.Text type="danger">{vnTime(d)} (quá hạn)</Typography.Text> : vnTime(d)),
          },
          { title: 'Tiến độ', key: 'progress', render: (_: unknown, t) => progress(t, manager) },
          {
            key: 'damage',
            render: (_: unknown, t) => manager && t.type === 'ROOM_CHECK' && t.inspectedAt && t.bookingId && (
              <Button size="small" onClick={(e) => { e.stopPropagation(); setDamage(t.bookingId) }}>Bồi thường</Button>
            ),
          },
        ]}
      />
        )}
      </QueryState>
      <RoomCheckDrawer bookingId={checking?.bookingId ?? null} room={checking && { id: checking.roomId, label: checking.roomLabel }}
        onClose={() => setChecking(null)} />
      <DoorCodeModal room={coding && { id: coding.roomId, label: coding.roomLabel }} onClose={() => setCoding(null)} />
      <DamageDrawer bookingId={damage} onClose={() => setDamage(null)} />
    </Space>
  )
}
