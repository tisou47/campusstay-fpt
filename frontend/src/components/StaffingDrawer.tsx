import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Drawer, Input, Radio, Select, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type Shift, type StaffPerson } from '../api/types'
import { shiftsOn, shiftText, WEEKDAYS, weekLabel } from '../lib/staffing'
import { useApiError } from '../lib/useApiError'
import { useCatalogs } from '../pages/RoomFormModal'

const QUEUE = 'QUEUE'
const same = (a: Shift[], b: Shift[]) => JSON.stringify(a) === JSON.stringify(b)

/** One person's buildings, shifts and tickets (spec nhan-vien-theo-khu 5.1–5.4). Each part saves on its own. */
export function StaffingDrawer({ person, week, editable, people, onClose }: {
  person: StaffPerson | null
  week: string
  editable: boolean
  people: StaffPerson[]
  onClose: () => void
}) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const { buildings } = useCatalogs()
  // Set once when the drawer opens (it is keyed by person): a save or a reload never wipes what is being typed.
  const [buildingIds, setBuildingIds] = useState(person?.buildings.map((b) => b.id) ?? [])
  const [mode, setMode] = useState<'WEEK' | 'TEMPLATE'>('WEEK')
  const [weekShifts, setWeekShifts] = useState<Shift[]>(person?.shifts ?? [])
  const [template, setTemplate] = useState<Shift[]>(person?.template ?? [])
  const [target, setTarget] = useState<number | typeof QUEUE>(QUEUE)
  const save = useMutation({
    mutationFn: ({ path, init }: { path: string; init: RequestInit; done: (r: unknown) => string }) => api<unknown>(path, init),
    onSuccess: (r, v) => {
      message.success(v.done(r)) // not returned: its promise ends only when the message closes, and would keep the buttons off
    },
    onError,
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ['staffing'] })
      qc.invalidateQueries({ queryKey: ['maintenance'] })
    },
  })
  if (!person) return <Drawer open={false} />

  const base = `/admin/staffing/${person.id}`
  const shifts = mode === 'WEEK' ? weekShifts : template
  const setShifts = mode === 'WEEK' ? setWeekShifts : setTemplate
  const change = (i: number, patch: Partial<Shift>) => setShifts(shifts.map((s, j) => (j === i ? { ...s, ...patch } : s)))
  const known = new Set(person.buildings.map((b) => b.id))

  return (
    <Drawer open onClose={onClose} size="large" title={person.fullName ?? person.email}>
      <Space orientation="vertical" size="large" style={{ width: '100%' }}>
        <section>
          <Typography.Title level={2} style={{ fontSize: 16 }}>Tòa phụ trách</Typography.Title>
          {editable ? (
            <Space orientation="vertical" style={{ width: '100%' }}>
              <Select mode="multiple" aria-label="Tòa phụ trách" style={{ width: '100%' }} value={buildingIds} onChange={setBuildingIds}
                placeholder="Chưa gán tòa nào"
                options={buildings.filter((b) => b.active || known.has(b.id)).map((b) => ({ value: b.id, label: b.code }))} />
              <Typography.Text type="secondary">Bỏ một tòa thì các phiếu chưa xong của tòa đó mà người này đang giữ trở về hàng chờ.</Typography.Text>
              <Button disabled={save.isPending}
                onClick={() => save.mutate({ path: `${base}/buildings`, init: json('PUT', { buildingIds }), done: () => 'Đã lưu tòa' })}>
                Lưu tòa
              </Button>
            </Space>
          ) : (
            <Typography.Text>{person.buildings.map((b) => b.code).join(', ') || 'Chưa gán tòa nào'}</Typography.Text>
          )}
        </section>

        <section>
          <Typography.Title level={2} style={{ fontSize: 16 }}>Ca trực</Typography.Title>
          {editable ? (
            <Space orientation="vertical" style={{ width: '100%' }}>
              <Radio.Group value={mode} onChange={(e) => setMode(e.target.value)} options={[
                { value: 'WEEK', label: `Tuần ${weekLabel(week)}` },
                { value: 'TEMPLATE', label: 'Mẫu hằng tuần' },
              ]} />
              <Typography.Text type="secondary">
                {mode === 'WEEK' ? 'Chỉ đổi tuần này; không có ca nào là nghỉ cả tuần.'
                  : 'Áp dụng từ tuần này trở đi, trừ các tuần đã sửa riêng; các tuần đã qua giữ nguyên.'}
              </Typography.Text>
              {shifts.map((s, i) => (
                <Space key={i} wrap>
                  <Select aria-label="Thứ" style={{ width: 120 }} value={s.weekday} onChange={(v) => change(i, { weekday: v })}
                    options={WEEKDAYS.map((label, d) => ({ value: d + 1, label }))} />
                  {/* The two hours stay on one line when the row wraps (375 px); 140 fits "02:00 PM" on a 12-hour browser. */}
                  <Space.Compact>
                    <Input type="time" aria-label="Giờ bắt đầu" style={{ width: 140 }} value={s.startsAt}
                      onChange={(e) => change(i, { startsAt: e.target.value })} />
                    <Input type="time" aria-label="Giờ kết thúc" style={{ width: 140 }} value={s.endsAt}
                      onChange={(e) => change(i, { endsAt: e.target.value })} />
                  </Space.Compact>
                  <Button onClick={() => setShifts(shifts.filter((_, j) => j !== i))}>Bỏ ca</Button>
                </Space>
              ))}
              <Typography.Text type="secondary">Giờ kết thúc sớm hơn giờ bắt đầu là ca qua đêm, hết vào hôm sau.</Typography.Text>
              <Space wrap>
                <Button onClick={() => setShifts([...shifts, { weekday: 1, startsAt: '08:00', endsAt: '16:00' }])}>Thêm ca</Button>
                {mode === 'WEEK' ? (
                  <>
                    <Button type="primary" disabled={save.isPending} onClick={() => save.mutate({
                      path: `${base}/weeks/${week}`, init: json('PUT', { shifts: weekShifts }), done: () => 'Đã lưu ca tuần này' })}>
                      Lưu ca tuần này
                    </Button>
                    {person.custom && (
                      <Button disabled={save.isPending} onClick={() => save.mutate({
                        path: `${base}/weeks/${week}`, init: json('DELETE'), done: () => 'Tuần này đã về theo mẫu' },
                        { onSuccess: () => setWeekShifts(person.template) })}>
                        Trở về mẫu
                      </Button>
                    )}
                  </>
                ) : (
                  <Button type="primary" disabled={save.isPending} onClick={() => save.mutate({
                    path: `${base}/template`, init: json('PUT', { shifts: template }), done: () => 'Đã lưu mẫu' },
                    // A week that follows the template shows the new one, unless it is being edited.
                    { onSuccess: () => !person.custom && same(weekShifts, person.shifts) && setWeekShifts(template) })}>
                    Lưu mẫu
                  </Button>
                )}
              </Space>
            </Space>
          ) : (
            <ul style={{ margin: 0, paddingLeft: 18 }}>
              {WEEKDAYS.map((label, d) => {
                const s = shiftsOn(person.shifts, d + 1)
                return s.length > 0 && <li key={label}>{label}: {s.map(shiftText).join(', ')}</li>
              })}
              {person.shifts.length === 0 && <li>Không có ca nào tuần này</li>}
            </ul>
          )}
        </section>

        <section>
          <Typography.Title level={2} style={{ fontSize: 16 }}>Phiếu sửa chữa đang giữ: {person.heldTickets}</Typography.Title>
          {editable && person.heldTickets > 0 && (
            <Space orientation="vertical" style={{ width: '100%' }}>
              <Select aria-label="Chuyển cho" style={{ width: '100%' }} value={target} onChange={setTarget} options={[
                { value: QUEUE, label: 'Trả về hàng chờ' },
                ...people.filter((p) => p.id !== person.id).map((p) => ({ value: p.id, label: p.fullName ?? p.email })),
              ]} />
              {target === QUEUE && (
                <Typography.Text type="secondary">
                  Phiếu về hàng chờ, chưa ai giữ. Nếu người này đang trực, lượt tự giao sau có thể giao lại cho người này.
                </Typography.Text>
              )}
              <Button disabled={save.isPending} onClick={() => save.mutate({
                path: `${base}/tickets/transfer`, init: json('POST', { toUserId: target === QUEUE ? null : target }),
                done: (r) => `Đã chuyển ${(r as { moved: number }).moved} phiếu`,
              })}>
                Chuyển phiếu
              </Button>
            </Space>
          )}
        </section>
      </Space>
    </Drawer>
  )
}
