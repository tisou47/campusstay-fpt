import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Select, Space, Tabs } from 'antd'
import { useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import { json, type CheckRun, type CheckRunStatus, type CheckSchedule, type PageResult } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { CheckScheduleModal, ResumeModal } from '../components/CheckScheduleModal'
import { useBusinessDay } from '../components/StayModals'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { CHECK_REPEAT, CHECK_SCOPE, nextText, runPeriod, runStatus, SCHEDULE_STATUS } from '../lib/roomCheck'
import { useApiError } from '../lib/useApiError'
import { useCatalogs } from './RoomFormModal'

const SIZE = 20

/** Kiểm tra phòng định kỳ: the runs to do, and the schedules that open them (spec 2026-12-23-kiem-tra-phong §5.4). */
export function RoomChecksPage() {
  const [params, setParams] = useSearchParams()
  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Kiểm tra phòng" />
      <Tabs activeKey={params.get('tab') ?? 'runs'} onChange={(tab) => setParams(tab === 'runs' ? {} : { tab }, { replace: true })}
        items={[{ key: 'runs', label: 'Đợt kiểm', children: <Runs /> }, { key: 'schedules', label: 'Lịch', children: <Schedules /> }]} />
    </Space>
  )
}

function Runs() {
  const navigate = useNavigate()
  const { buildings } = useCatalogs()
  const [buildingId, setBuildingId] = useState<number>()
  const [status, setStatus] = useState<CheckRunStatus>()
  const [page, setPage] = useState(0)
  const params = new URLSearchParams({ page: String(page), size: String(SIZE) })
  if (buildingId) params.set('buildingId', String(buildingId))
  if (status) params.set('status', status)
  const list = useQuery({
    queryKey: ['check-runs', 'list', params.toString()],
    queryFn: () => api<PageResult<CheckRun>>(`/admin/check-runs?${params}`),
    placeholderData: keepPreviousData,
  })
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Space wrap>
        <Select allowClear placeholder="Mọi tòa" aria-label="Tòa" style={{ width: 140 }} value={buildingId}
          onChange={(v) => { setBuildingId(v); setPage(0) }} options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
        <Select allowClear placeholder="Mọi trạng thái" aria-label="Trạng thái" style={{ width: 180 }} value={status}
          onChange={(v) => { setStatus(v); setPage(0) }}
          options={[{ value: 'OPEN', label: 'Đang kiểm' }, { value: 'SUBMITTED', label: 'Đã gửi kết quả' }]} />
      </Space>
      <QueryState query={list} errorText="Không tải được danh sách đợt kiểm.">
        {(data) => (
          <DataTable<CheckRun>
            rowKey="id"
            dataSource={data.items}
            locale={{ emptyText: 'Chưa có đợt kiểm nào. Đợt tự mở khi tới ngày của lịch.' }}
            pagination={{ current: page + 1, pageSize: SIZE, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
            onRow={(r) => ({ onClick: () => navigate(`/room-checks/${r.id}`), style: { cursor: 'pointer' } })}
            columns={[
              {
                title: 'Mã', dataIndex: 'code',
                render: (code: string, r) => (
                  <Button type="link" style={{ padding: 0, height: 'auto' }}
                    onClick={(e) => { e.stopPropagation(); navigate(`/room-checks/${r.id}`) }}>{code}</Button>
                ),
              },
              { title: 'Lịch', dataIndex: 'scheduleName', ellipsis: true, render: (n: string, r) => (r.followUpOfCode ? `${n} (kiểm bù ${r.followUpOfCode})` : n) },
              { title: 'Tòa', dataIndex: 'buildingCode' },
              { title: 'Thời gian', key: 'period', render: (_: unknown, r) => runPeriod(r) },
              { title: 'Đã kiểm', key: 'progress', align: 'right', render: (_: unknown, r) => `${r.done}/${r.rooms}` },
              { title: 'Món hỏng, mất', dataIndex: 'broken', align: 'right' },
              { title: 'Trạng thái', key: 'status', render: (_: unknown, r) => <StatusTag tone={runStatus(r)[1]}>{runStatus(r)[0]}</StatusTag> },
            ]}
          />
        )}
      </QueryState>
    </Space>
  )
}

function Schedules() {
  const canEdit = useHasRole('DORM_MANAGER')
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const today = useBusinessDay()
  const [form, setForm] = useState<{ open: boolean; schedule: CheckSchedule | null }>({ open: false, schedule: null })
  const [late, setLate] = useState<CheckSchedule | null>(null)
  const list = useQuery({ queryKey: ['check-schedules'], queryFn: () => api<CheckSchedule[]>('/admin/check-schedules') })
  const toggle = useMutation({
    mutationFn: ({ s, startOn }: { s: CheckSchedule; startOn?: string }) => (s.status === 'ACTIVE'
      ? api(`/admin/check-schedules/${s.id}/pause`, json('POST'))
      : api(`/admin/check-schedules/${s.id}/resume`, json('POST', { startOn }))),
    onSuccess: (_, { s }) => {
      message.success(s.status === 'ACTIVE' ? 'Đã tạm dừng lịch' : 'Lịch chạy lại')
      setLate(null)
    },
    onError,
    onSettled: () => qc.invalidateQueries({ queryKey: ['check-schedules'] }),
  })
  const press = (s: CheckSchedule) =>
    (s.status === 'PAUSED' && s.nextOn && today && s.nextOn <= today ? setLate(s) : toggle.mutate({ s }))
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      {canEdit && <Button type="primary" onClick={() => setForm({ open: true, schedule: null })}>Tạo lịch</Button>}
      <QueryState query={list} errorText="Không tải được lịch kiểm tra.">
        {(data) => (
          <DataTable<CheckSchedule>
            rowKey="id"
            dataSource={data}
            pagination={false}
            locale={{ emptyText: 'Chưa có lịch kiểm tra nào.' }}
            columns={[
              { title: 'Tên', dataIndex: 'name', ellipsis: true },
              { title: 'Tòa', dataIndex: 'buildingCode' },
              { title: 'Nhóm phòng', dataIndex: 'scope', render: (s: CheckSchedule['scope']) => CHECK_SCOPE[s] },
              { title: 'Lặp lại', dataIndex: 'repeat', render: (r: CheckSchedule['repeat']) => CHECK_REPEAT[r] },
              { title: 'Lượt kế tiếp', key: 'next', render: (_: unknown, s) => nextText(s) },
              { title: 'Số ngày', dataIndex: 'days', align: 'right' },
              { title: 'Trạng thái', dataIndex: 'status', render: (s: CheckSchedule['status']) => <StatusTag tone={SCHEDULE_STATUS[s][1]}>{SCHEDULE_STATUS[s][0]}</StatusTag> },
              ...(canEdit ? [{
                title: 'Thao tác', key: 'act',
                render: (_: unknown, s: CheckSchedule) => s.status !== 'DONE' && (
                  <Space>
                    <Button size="small" data-testid={`edit-${s.id}`} onClick={() => setForm({ open: true, schedule: s })}>Sửa</Button>
                    <Button size="small" data-testid={`toggle-${s.id}`} loading={toggle.isPending && toggle.variables.s.id === s.id} onClick={() => press(s)}>
                      {s.status === 'ACTIVE' ? 'Tạm dừng' : 'Chạy lại'}
                    </Button>
                  </Space>
                ),
              }] : []),
            ]}
          />
        )}
      </QueryState>
      {canEdit && <CheckScheduleModal {...form} onClose={() => setForm({ ...form, open: false })} />}
      <ResumeModal schedule={late} busy={toggle.isPending} onClose={() => setLate(null)} onPick={(startOn) => toggle.mutate({ s: late!, startOn })} />
    </Space>
  )
}
