import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Flex, Input, List, Modal, Popconfirm, Radio, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../../api/client'
import { json, type ClockInfo, type StudentFamilyDay } from '../../api/types'
import { QueryState } from '../../components/ui/QueryState'
import { StatusTag } from '../../components/ui/StatusTag'
import { guestName, GUEST_STATUS, slotTime } from '../../lib/familyDay'
import { vnTime } from '../../lib/tasks'
import { useApiError } from '../../lib/useApiError'
import { fmtDate } from '../TermsPage'

const KEY = ['me', 'family-days']

/** "Ngày gia đình" in "Phòng của tôi" (đặc tả 2026-12-23 §5.2): only shown when there is a day to see. */
export function FamilyDayCard() {
  const query = useQuery({ queryKey: KEY, queryFn: () => api<StudentFamilyDay[]>('/me/family-days') })
  const [registering, setRegistering] = useState<number | null>(null)
  const target = query.data?.find((d) => d.id === registering)
  if (query.data?.length === 0 || query.isPending) return null
  return (
    <Card title="Ngày gia đình">
      <QueryState query={query} errorText="Không tải được ngày gia đình.">
        {(days) => (
          <Space orientation="vertical" size="large" style={{ width: '100%' }}>
            {days.map((d) => <Day key={d.id} day={d} onRegister={() => setRegistering(d.id)} />)}
          </Space>
        )}
      </QueryState>
      {target && <RegisterModal day={target} onClose={() => setRegistering(null)} />}
    </Card>
  )
}

function Day({ day, onRegister }: { day: StudentFamilyDay; onRegister: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const cancel = useMutation({
    mutationFn: () => api(`/me/family-days/${day.id}/registration`, { method: 'DELETE' }),
    onSuccess: () => message.success('Đã hủy đăng ký'),
    onError,
    onSettled: () => qc.invalidateQueries({ queryKey: KEY }),
  })
  const { data: clock } = useQuery({ queryKey: ['clock'], queryFn: () => api<ClockInfo>('/clock') })
  const closed = clock !== undefined && Date.parse(clock.now) > Date.parse(day.registrationClosesAt)
  const whyNot = closed ? 'Đã hết hạn đăng ký' : day.slots.every((s) => s.remaining === 0) ? 'Các khung giờ đã hết chỗ' : null
  const reg = day.registration
  return (
    <Space orientation="vertical" size={6} style={{ width: '100%' }}>
      <Typography.Text strong>{day.title} · {fmtDate(day.heldOn)}</Typography.Text>
      <Typography.Text type="secondary">Nơi tiếp: {day.area} · Tòa {day.buildingCodes.join(', ')}</Typography.Text>
      {day.note && <Typography.Text style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{day.note}</Typography.Text>}
      {day.cancelReason !== null && (
        <Alert type="warning" showIcon title="Ngày gia đình đã bị hủy"
          description={<span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>Lý do: {day.cancelReason}</span>} />
      )}
      {reg ? (
        <>
          <Typography.Text>Khung giờ của bạn: {slotTime(reg)}</Typography.Text>
          <List size="small" dataSource={reg.guests}
            renderItem={(g) => (
              <List.Item key={g.id} style={{ paddingInline: 0 }}>
                <Flex justify="space-between" gap={8} wrap style={{ width: '100%' }}>
                  <span>
                    <Typography.Text strong={g.fullName !== null} type={g.fullName === null ? 'secondary' : undefined}>{guestName(g.fullName)}</Typography.Text>
                    {g.relationship && <Typography.Text type="secondary"> · {g.relationship} · {g.birthYear}</Typography.Text>}
                  </span>
                  <StatusTag tone={GUEST_STATUS[g.status].tone}>{GUEST_STATUS[g.status].label}</StatusTag>
                </Flex>
              </List.Item>
            )} />
          {reg.canCancel && (
            <Popconfirm title="Hủy đăng ký người thân cho ngày này?" okText="Hủy đăng ký" cancelText="Thôi" onConfirm={() => cancel.mutate()}>
              <Button danger loading={cancel.isPending} style={{ alignSelf: 'flex-start' }}>Hủy đăng ký</Button>
            </Popconfirm>
          )}
        </>
      ) : day.canRegister ? (
        <>
          <Typography.Text type="secondary">Hạn đăng ký: {vnTime(day.registrationClosesAt)}</Typography.Text>
          <Button type="primary" onClick={onRegister} style={{ alignSelf: 'flex-start' }}>Đăng ký người thân</Button>
        </>
      ) : day.cancelReason === null && whyNot && <Typography.Text type="secondary">{whyNot}</Typography.Text>}
    </Space>
  )
}

interface GuestDraft { fullName: string; relationship: string; birthYear: string }
const EMPTY: GuestDraft = { fullName: '', relationship: '', birthYear: '' }

/** The server checks the rest (an adult, free places, the deadline) and its message is shown as is. */
function guestProblem(g: GuestDraft): string | null {
  const name = g.fullName.trim()
  if (name.length < 2 || name.length > 100) return 'Họ tên từ 2 đến 100 ký tự'
  if (!g.relationship.trim()) return 'Nhập quan hệ'
  if (!/^\d{4}$/.test(g.birthYear.trim())) return 'Năm sinh gồm 4 chữ số'
  return null
}

function RegisterModal({ day, onClose }: { day: StudentFamilyDay; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [slotId, setSlotId] = useState<number>()
  const [guests, setGuests] = useState<GuestDraft[]>([EMPTY])
  const [tried, setTried] = useState(false)
  const send = useMutation({
    mutationFn: () => api<StudentFamilyDay>(`/me/family-days/${day.id}/registration`, json('POST', {
      slotId,
      guests: guests.map((g) => ({ fullName: g.fullName.trim(), relationship: g.relationship.trim(), birthYear: Number(g.birthYear.trim()) })),
    })),
    onSuccess: () => {
      message.success('Đã đăng ký người thân')
      qc.invalidateQueries({ queryKey: KEY })
      onClose()
    },
    onError: (e) => {
      onError(e)
      // The places left, or the deadline, may be why.
      qc.invalidateQueries({ queryKey: KEY })
      qc.invalidateQueries({ queryKey: ['clock'] })
    },
  })
  const set = (i: number, field: keyof GuestDraft, value: string) => setGuests(guests.map((g, j) => (j === i ? { ...g, [field]: value } : g)))
  const submit = () => {
    setTried(true)
    if (slotId !== undefined && guests.every((g) => !guestProblem(g))) send.mutate()
  }
  return (
    <Modal open title={`Đăng ký người thân · ${fmtDate(day.heldOn)}`} okText="Đăng ký" cancelText="Đóng" onOk={submit} onCancel={onClose}
      confirmLoading={send.isPending}>
      <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
        <Typography.Text type="secondary">Tên người thân được dùng để kiểm tại quầy rồi tự xóa (mặc định sau 90 ngày).</Typography.Text>
        <div>
          <Typography.Text strong>Khung giờ</Typography.Text>
          <Radio.Group value={slotId} onChange={(e) => setSlotId(e.target.value)} style={{ display: 'flex', flexDirection: 'column', gap: 4, marginTop: 4 }}>
            {day.slots.map((s) => (
              <Radio key={s.id} value={s.id} disabled={s.remaining === 0}>
                {slotTime(s)} · {s.remaining === 0 ? 'hết chỗ' : `còn ${s.remaining} chỗ`}
              </Radio>
            ))}
          </Radio.Group>
          {tried && slotId === undefined && <Typography.Text type="danger">Chọn một khung giờ</Typography.Text>}
        </div>
        {guests.map((g, i) => {
          const n = i + 1
          const problem = tried ? guestProblem(g) : null
          return (
            // eslint-disable-next-line react/no-array-index-key -- rows have no id until sent
            <Space key={i} orientation="vertical" size={4} style={{ width: '100%' }}>
              <Flex justify="space-between" align="center">
                <Typography.Text strong>Người thân {n}</Typography.Text>
                {guests.length > 1 && <Button size="small" type="link" danger onClick={() => setGuests(guests.filter((_, j) => j !== i))}>Bỏ</Button>}
              </Flex>
              <Input aria-label={`Họ tên người thân ${n}`} placeholder="Họ tên" maxLength={100} value={g.fullName} onChange={(e) => set(i, 'fullName', e.target.value)} />
              <Flex gap={8}>
                <Input aria-label={`Quan hệ người thân ${n}`} placeholder="Quan hệ (bố, mẹ…)" maxLength={40} value={g.relationship}
                  onChange={(e) => set(i, 'relationship', e.target.value)} />
                <Input aria-label={`Năm sinh người thân ${n}`} placeholder="Năm sinh" inputMode="numeric" maxLength={4} style={{ width: 110, flex: 'none' }}
                  value={g.birthYear} onChange={(e) => set(i, 'birthYear', e.target.value)} />
              </Flex>
              {problem && <Typography.Text type="danger">{problem}</Typography.Text>}
            </Space>
          )
        })}
        <Flex gap={8} align="center" wrap>
          <Button disabled={guests.length >= day.maxGuests} onClick={() => setGuests([...guests, EMPTY])}>Thêm người thân</Button>
          <Typography.Text type="secondary">Tối đa {day.maxGuests} người, ít nhất một người từ 18 tuổi.</Typography.Text>
        </Flex>
      </Space>
    </Modal>
  )
}
