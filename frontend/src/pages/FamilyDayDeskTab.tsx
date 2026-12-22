import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Checkbox, Input, Modal, Popconfirm, Select, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type ClockInfo, type DeskGuest, type FamilyDay, type GuestStatus, type PageResult } from '../api/types'
import { useBusinessDay } from '../components/StayModals'
import { DataTable } from '../components/ui/DataTable'
import { LoadError, QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { guestName, GUEST_STATUS, slotTime } from '../lib/familyDay'
import { useApiError } from '../lib/useApiError'
import { fmtDate } from './TermsPage'

type Action = 'check-in' | 'check-out' | 'undo-check-in'

/** Lễ tân, "Ngày gia đình" (đặc tả 2026-12-23 §5.3): today's guests by default; in, out, and undoing a wrong "in". */
export function FamilyDayDeskTab() {
  const today = useBusinessDay()
  const clock = useQuery({ queryKey: ['clock'], queryFn: () => api<ClockInfo>('/clock') })
  // shortcut: only the 20 latest days can be picked; enough for the desk, add paging if older days are ever needed.
  const days = useQuery({ queryKey: ['family-days', 0], queryFn: () => api<PageResult<FamilyDay>>('/admin/family-days?page=0&size=20') })
  const [picked, setPicked] = useState<number>()
  const [typed, setTyped] = useState('')
  const [q, setQ] = useState('')
  const [slotId, setSlotId] = useState<number>()
  const [status, setStatus] = useState<GuestStatus>()
  const [page, setPage] = useState(0)
  const [checking, setChecking] = useState<DeskGuest | null>(null)

  const todays = days.data?.items.filter((d) => d.heldOn === today) ?? []
  // A day cancelled and made again on the same date: open the live one.
  const dayId = picked ?? (todays.find((d) => d.status !== 'CANCELLED') ?? todays[0])?.id
  const day = days.data?.items.find((d) => d.id === dayId)
  const params = `q=${encodeURIComponent(q)}&slotId=${slotId ?? ''}&status=${status ?? ''}&page=${page}&size=50`
  const guests = useQuery({
    queryKey: ['family-day-guests', dayId, params],
    queryFn: () => api<PageResult<DeskGuest>>(`/admin/family-days/${dayId}/guests?${params}`),
    enabled: dayId !== undefined,
    refetchInterval: 30_000, // "may come in" and "overdue" change with the clock, and the other desk writes too
  })
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const write = useMutation({
    mutationFn: ({ id, action }: { id: number; action: Action }) =>
      api<DeskGuest>(`/admin/family-day-guests/${id}/${action}`, action === 'check-in' ? json('POST', { identityChecked: true }) : { method: 'POST' }),
    onSuccess: () => {
      message.success('Đã ghi')
      setChecking(null)
    },
    onError,
    // Refused or not, the list shows what the other desk did.
    onSettled: () => qc.invalidateQueries({ queryKey: ['family-day-guests'] }),
  })
  const reset = (f: () => void) => {
    f()
    setPage(0)
  }

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Space wrap>
        <Select aria-label="Ngày gia đình" placeholder="Chọn ngày gia đình" style={{ width: 300 }} value={dayId} loading={days.isPending}
          options={days.data?.items.map((d) => ({ value: d.id, label: `${fmtDate(d.heldOn)} · ${d.title}` }))}
          onChange={(v: number) => reset(() => {
            setPicked(v)
            setSlotId(undefined)
          })} />
        <Select aria-label="Khung giờ" placeholder="Mọi khung giờ" allowClear style={{ width: 160 }} value={slotId}
          options={day?.slots.map((s) => ({ value: s.id, label: slotTime(s) }))} onChange={(v?: number) => reset(() => setSlotId(v))} />
        <Select aria-label="Trạng thái khách" placeholder="Mọi trạng thái" allowClear style={{ width: 160 }} value={status}
          options={(Object.keys(GUEST_STATUS) as GuestStatus[]).map((s) => ({ value: s, label: GUEST_STATUS[s].label }))}
          onChange={(v?: GuestStatus) => reset(() => setStatus(v))} />
        <Space.Compact>
          <Input aria-label="Tìm khách" placeholder="Tên khách, tên hoặc MSSV sinh viên" style={{ width: 260 }} value={typed}
            onChange={(e) => setTyped(e.target.value)} onPressEnter={() => reset(() => setQ(typed.trim()))} />
          <Button onClick={() => reset(() => setQ(typed.trim()))}>Tìm</Button>
        </Space.Compact>
      </Space>
      {dayId === undefined ? (
        days.isError || clock.isError ? (
          <LoadError text="Không tải được ngày gia đình." retrying={days.isFetching || clock.isFetching}
            onRetry={() => [days, clock].filter((x) => x.isError).forEach((x) => x.refetch())} />
        ) : days.isSuccess && today !== null && <Typography.Text type="secondary">Hôm nay không có ngày gia đình. Chọn ngày khác ở ô trên.</Typography.Text>
      ) : (
        <QueryState query={guests} errorText="Không tải được danh sách khách.">
          {(data) => (
            <DataTable<DeskGuest> rowKey="id" size="small" dataSource={data.items} locale={{ emptyText: 'Không có khách nào.' }}
              pagination={{ current: page + 1, pageSize: 50, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
              columns={[
                {
                  title: 'Khách', key: 'name', ellipsis: true,
                  render: (_: unknown, g) => (g.fullName === null ? <Typography.Text type="secondary">{guestName(null)}</Typography.Text> : g.fullName),
                },
                { title: 'Quan hệ', dataIndex: 'relationship', width: 90, ellipsis: true, render: (r: string | null) => r ?? '—' },
                {
                  title: 'Sinh viên', key: 'student', width: 220, ellipsis: true,
                  render: (_: unknown, g) => <span title={g.studentName}>{g.studentCode} · {g.room ?? 'đã rời'}</span>,
                },
                { title: 'Khung giờ', key: 'slot', width: 110, render: (_: unknown, g) => slotTime(g) },
                { title: 'Trạng thái', dataIndex: 'status', width: 130, render: (s: GuestStatus) => <StatusTag tone={GUEST_STATUS[s].tone}>{GUEST_STATUS[s].label}</StatusTag> },
                {
                  title: '', key: 'actions', width: 170,
                  render: (_: unknown, g) => (
                    <Space>
                      {g.status === 'NOT_ARRIVED' && g.canCheckIn && <Button size="small" type="primary" onClick={() => setChecking(g)}>Ghi vào</Button>}
                      {(g.status === 'INSIDE' || g.status === 'OVERDUE') && (
                        <>
                          <Button size="small" type="primary" disabled={write.isPending} onClick={() => write.mutate({ id: g.id, action: 'check-out' })}>Ghi ra</Button>
                          <Popconfirm title={g.status === 'OVERDUE' ? 'Trả khách này về Không đến?' : 'Trả khách này về Chưa tới?'}
                            description={g.status === 'OVERDUE' ? 'Khung giờ đã qua nên sẽ không ghi vào lại được. Khách đã về thì bấm Ghi ra.' : 'Chỉ dùng khi bấm nhầm người.'} okText="Hoàn tác" cancelText="Thôi"
                            onConfirm={() => write.mutate({ id: g.id, action: 'undo-check-in' })}>
                            <Button size="small" disabled={write.isPending}>Hoàn tác</Button>
                          </Popconfirm>
                        </>
                      )}
                    </Space>
                  ),
                },
              ]} />
          )}
        </QueryState>
      )}
      {checking && (
        <CheckInModal guest={checking} sending={write.isPending} onClose={() => setChecking(null)}
          onOk={() => write.mutate({ id: checking.id, action: 'check-in' })} />
      )}
    </Space>
  )
}

function CheckInModal({ guest, sending, onClose, onOk }: { guest: DeskGuest; sending: boolean; onClose: () => void; onOk: () => void }) {
  const [checked, setChecked] = useState(false)
  return (
    <Modal open title="Ghi khách vào" okText="Ghi vào" cancelText="Đóng" okButtonProps={{ disabled: !checked }} confirmLoading={sending}
      onOk={onOk} onCancel={onClose}>
      <Space orientation="vertical">
        <Typography.Text strong>{guestName(guest.fullName)}{guest.relationship && ` · ${guest.relationship} · ${guest.birthYear}`}</Typography.Text>
        <Typography.Text>Người thân của {guest.studentName} ({guest.studentCode}) · {slotTime(guest)}</Typography.Text>
        <Checkbox checked={checked} onChange={(e) => setChecked(e.target.checked)}>Đã kiểm giấy tờ</Checkbox>
      </Space>
    </Modal>
  )
}
