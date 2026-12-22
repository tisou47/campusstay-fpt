import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Descriptions, List, Modal, Segmented, Space, Typography } from 'antd'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, ApiErrorResponse } from '../api/client'
import { json, type CheckRoom, type CheckRoomStatus, type CheckRun, type CheckRunDetail } from '../api/types'
import { CheckRoomDrawer } from '../components/CheckRoomDrawer'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { ROOM_STATUS, runPeriod, runStatus } from '../lib/roomCheck'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'

/** One run: its rooms, and handing the result in. Built for a phone, staff check as they walk. */
export function RoomCheckRunPage() {
  const id = Number(useParams().id)
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [filter, setFilter] = useState<CheckRoomStatus | 'ALL'>('ALL')
  const [room, setRoom] = useState<CheckRoom | null>(null)
  const [left, setLeft] = useState<{ pending: number; unreachable: number } | null>(null)
  const detail = useQuery({ queryKey: ['check-runs', 'detail', id], queryFn: () => api<CheckRunDetail>(`/admin/check-runs/${id}`) })
  const submit = useMutation({
    mutationFn: (confirmed: boolean) => api<{ run: CheckRun; followUpId: number | null }>(`/admin/check-runs/${id}/submit`, json('POST', { confirmed })),
    onSuccess: (r) => {
      setLeft(null)
      message.success(r.followUpId ? 'Đã gửi kết quả và mở đợt kiểm bù' : 'Đã gửi kết quả')
    },
    onError: (e) => {
      if (e instanceof ApiErrorResponse && e.code === 'ROOMS_LEFT') return setLeft(e.details as { pending: number; unreachable: number })
      setLeft(null)
      onError(e)
    },
    onSettled: () => qc.invalidateQueries({ queryKey: ['check-runs'] }),
  })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <Link to="/room-checks">← Mọi đợt kiểm</Link>
      <QueryState query={detail} errorText="Không tải được đợt kiểm.">
        {({ run, rooms }) => {
          const count = (s: CheckRoomStatus) => rooms.filter((r) => r.status === s).length
          const shown = filter === 'ALL' ? rooms : rooms.filter((r) => r.status === filter)
          return (
            <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
              <PageHeader title={`${run.code} — ${run.scheduleName}`}
                extra={run.status === 'OPEN' && <Button type="primary" loading={submit.isPending} onClick={() => submit.mutate(false)}>Gửi kết quả</Button>} />
              <Descriptions size="small" column={{ xs: 1, md: 2 }} items={[
                { key: 'status', label: 'Trạng thái', children: <StatusTag tone={runStatus(run)[1]}>{runStatus(run)[0]}</StatusTag> },
                { key: 'period', label: 'Thời gian', children: runPeriod(run) },
                { key: 'done', label: 'Đã kiểm', children: `${run.done}/${run.rooms} phòng` },
                { key: 'broken', label: 'Món hỏng, mất', children: run.broken },
                ...(run.followUpOfCode ? [{ key: 'of', label: 'Kiểm bù cho', children: run.followUpOfCode }] : []),
              ]} />
              <div style={{ overflowX: 'auto' }}>
                <Segmented value={filter} onChange={setFilter} options={[
                  { value: 'ALL', label: `Tất cả (${rooms.length})` },
                  { value: 'PENDING', label: `Chưa kiểm (${count('PENDING')})` },
                  { value: 'DONE', label: `Đã kiểm (${count('DONE')})` },
                  { value: 'UNREACHABLE', label: `Không vào được (${count('UNREACHABLE')})` },
                ]} />
              </div>
              <List bordered dataSource={shown} rowKey="roomId" locale={{ emptyText: 'Không có phòng nào.' }}
                renderItem={(r) => (
                  <List.Item style={{ gap: 12 }}
                    actions={[<Button key="open" data-testid={`room-${r.roomId}`} onClick={() => setRoom(r)}>{run.status === 'OPEN' && r.status !== 'DONE' ? 'Kiểm' : 'Xem'}</Button>]}>
                    <List.Item.Meta
                      title={<Space wrap>{r.roomLabel}<StatusTag tone={ROOM_STATUS[r.status][1]}>{ROOM_STATUS[r.status][0]}</StatusTag>
                        {r.broken > 0 && <StatusTag tone="error">{r.broken} món hỏng, mất</StatusTag>}</Space>}
                      description={r.checkedAt && <Typography.Text type="secondary" style={{ overflowWrap: 'anywhere' }}>{r.checkedBy}, {vnTime(r.checkedAt)}</Typography.Text>}
                    />
                  </List.Item>
                )} />
              <Modal title="Gửi kết quả khi chưa kiểm hết?" open={left !== null} okText="Vẫn gửi" cancelText="Quay lại" confirmLoading={submit.isPending}
                onOk={() => submit.mutate(true)} onCancel={() => setLeft(null)}>
                Còn {left?.pending} phòng chưa kiểm và {left?.unreachable} phòng không vào được.{' '}
                {run.followUpOfCode
                  ? 'Đây đã là đợt kiểm bù nên hệ thống không mở thêm đợt nào cho các phòng này.'
                  : 'Các phòng này chuyển sang một đợt kiểm bù 3 ngày, mở ngay hôm nay; sinh viên ở đó được báo.'}
              </Modal>
              <CheckRoomDrawer key={room?.roomId} runId={id} room={room} editable={run.status === 'OPEN'} onClose={() => setRoom(null)} />
            </Space>
          )
        }}
      </QueryState>
    </Space>
  )
}
