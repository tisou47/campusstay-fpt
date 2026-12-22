import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Checkbox, DatePicker, Descriptions, Drawer, Flex, Form, Input, InputNumber, Modal, Space, Typography } from 'antd'
import type { Dayjs } from 'dayjs'
import { useEffect, useRef, useState } from 'react'
import { api } from '../api/client'
import { json, type FamilyDay, type FamilyDaySlot, type PageResult } from '../api/types'
import { REASON_RULES } from '../components/LateRequestModal'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag, type Tone } from '../components/ui/StatusTag'
import { slotTime } from '../lib/familyDay'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { useCatalogs } from './RoomFormModal'
import { fmtDate } from './TermsPage'

const STATUS: Record<FamilyDay['status'], { label: string; tone: Tone }> = {
  UPCOMING: { label: 'Sắp tới', tone: 'info' },
  ENDED: { label: 'Đã kết thúc', tone: 'neutral' },
  CANCELLED: { label: 'Đã hủy', tone: 'error' },
}
const MAX_SLOTS = 12
const HHMM = /^([01]\d|2[0-3]):[0-5]\d$/
const sum = (slots: FamilyDaySlot[], k: 'registered' | 'capacity') => slots.reduce((n, s) => n + s[k], 0)

/** Quản lý KTX, "Ngày gia đình" (đặc tả 2026-12-23 §5.1, §5.5): the days, publishing one, and each slot's numbers. */
export function FamilyDaysPage() {
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState<number | null>(null)
  const [creating, setCreating] = useState(false)
  const query = useQuery({
    queryKey: ['family-days', page],
    queryFn: () => api<PageResult<FamilyDay>>(`/admin/family-days?page=${page}&size=20`),
  })
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <PageHeader title="Ngày gia đình" extra={<Button type="primary" onClick={() => setCreating(true)}>Công bố ngày mới</Button>} />
      <QueryState query={query} errorText="Không tải được danh sách ngày gia đình.">
        {(data) => (
          <DataTable<FamilyDay> rowKey="id" dataSource={data.items} locale={{ emptyText: 'Chưa có ngày gia đình nào.' }}
            onRow={(d) => ({ onClick: () => setOpen(d.id), style: { cursor: 'pointer' } })}
            pagination={{ current: page + 1, pageSize: 20, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
            columns={[
              { title: 'Ngày', dataIndex: 'heldOn', width: 110, render: fmtDate },
              { title: 'Tên', dataIndex: 'title', ellipsis: true },
              { title: 'Tòa', key: 'buildings', width: 160, ellipsis: true, render: (_: unknown, d) => d.buildingCodes.join(', ') },
              { title: 'Đăng ký / chỗ', key: 'count', width: 120, render: (_: unknown, d) => `${sum(d.slots, 'registered')}/${sum(d.slots, 'capacity')}` },
              {
                title: 'Trạng thái', key: 'status', width: 260, ellipsis: true,
                render: (_: unknown, d) => (
                  <span title={d.cancelReason ?? ''}>
                    <StatusTag tone={STATUS[d.status].tone}>{STATUS[d.status].label}</StatusTag> {d.cancelReason}
                  </span>
                ),
              },
            ]} />
        )}
      </QueryState>
      {open !== null && <DayDrawer id={open} onClose={() => setOpen(null)} />}
      {creating && <CreateModal onClose={() => setCreating(false)} />}
    </Space>
  )
}

function DayDrawer({ id, onClose }: { id: number; onClose: () => void }) {
  const query = useQuery({ queryKey: ['family-days', 'one', id], queryFn: () => api<FamilyDay>(`/admin/family-days/${id}`) })
  const [cancelling, setCancelling] = useState(false)
  const d = query.data
  return (
    <Drawer open size="large" title={d ? `${d.title} · ${fmtDate(d.heldOn)}` : 'Ngày gia đình'} onClose={onClose}
      extra={d?.canCancel && <Button danger onClick={() => setCancelling(true)}>Hủy ngày</Button>}>
      <QueryState query={query} errorText="Không tải được ngày gia đình.">
        {(d) => (
          <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
            <Descriptions column={1} size="small">
              <Descriptions.Item label="Trạng thái"><StatusTag tone={STATUS[d.status].tone}>{STATUS[d.status].label}</StatusTag></Descriptions.Item>
              {d.cancelReason && (
                <Descriptions.Item label="Lý do hủy"><span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{d.cancelReason}</span></Descriptions.Item>
              )}
              <Descriptions.Item label="Nơi tiếp">{d.area}</Descriptions.Item>
              <Descriptions.Item label="Tòa">{d.buildingCodes.join(', ')}</Descriptions.Item>
              <Descriptions.Item label="Hạn đăng ký">{vnTime(d.registrationClosesAt)}</Descriptions.Item>
              <Descriptions.Item label="Khách tối đa mỗi sinh viên">{d.maxGuests}</Descriptions.Item>
              {d.note && <Descriptions.Item label="Ghi chú"><span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{d.note}</span></Descriptions.Item>}
              <Descriptions.Item label="Người công bố">{d.createdBy} · {vnTime(d.createdAt)}</Descriptions.Item>
            </Descriptions>
            <DataTable<FamilyDaySlot> rowKey="id" size="small" pagination={false} dataSource={d.slots}
              columns={[
                { title: 'Khung giờ', key: 'time', width: 110, render: (_: unknown, s) => slotTime(s) },
                { title: 'Số chỗ', dataIndex: 'capacity', width: 70 },
                { title: 'Đăng ký', dataIndex: 'registered', width: 75 },
                { title: 'Đã tới', dataIndex: 'arrived', width: 70 },
                { title: 'Đang ở trong', dataIndex: 'inside', width: 100 },
                { title: 'Quá giờ', dataIndex: 'overdue', width: 75 },
                { title: 'Không đến', dataIndex: 'noShow', width: 85 },
              ]} />
          </Space>
        )}
      </QueryState>
      {cancelling && <CancelModal id={id} onClose={() => setCancelling(false)} />}
    </Drawer>
  )
}

function CancelModal({ id, onClose }: { id: number; onClose: () => void }) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const cancel = useMutation({
    mutationFn: (reason: string) => api<FamilyDay>(`/admin/family-days/${id}/cancel`, json('POST', { reason })),
    onSuccess: () => {
      message.success('Đã hủy ngày gia đình')
      onClose()
    },
    onError,
    onSettled: () => qc.invalidateQueries({ queryKey: ['family-days'] }),
  })
  return (
    <Modal open title="Hủy ngày gia đình" okText="Hủy ngày" cancelText="Đóng" okButtonProps={{ danger: true }} confirmLoading={cancel.isPending}
      onOk={() => form.submit()} onCancel={onClose}>
      <Typography.Paragraph type="secondary">Sinh viên đã đăng ký nhận được lý do này. Không hoàn tác được.</Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={(v: { reason: string }) => cancel.mutate(v.reason.trim())}>
        <Form.Item name="reason" label="Lý do hủy" rules={REASON_RULES}>
          <Input.TextArea rows={4} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}

interface Draft {
  title: string
  area: string
  note?: string
  buildingIds: number[]
  heldOn: Dayjs
  closesOn: Dayjs
  closesAt: string
  maxGuests: number
  slots: { startsAt: string; endsAt: string; capacity: number }[]
}

const timeRules = [{ required: true, pattern: HHMM, message: 'Giờ dạng 09:00' }]

/** Publishing cannot be undone or edited (§5.1.3): fill in, then confirm. The server checks overlaps and the deadline. */
function CreateModal({ onClose }: { onClose: () => void }) {
  const [form] = Form.useForm<Draft>()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const { buildings } = useCatalogs()
  const [draft, setDraft] = useState<Draft | null>(null)
  const sending = useRef(false)
  useEffect(() => form.setFieldsValue({ slots: [{} as Draft['slots'][0]] }), [form])
  const post = useMutation({
    mutationFn: (d: Draft) => api<FamilyDay>('/admin/family-days', json('POST', {
      title: d.title.trim(), area: d.area.trim(), note: d.note?.trim() || null, buildingIds: d.buildingIds,
      heldOn: d.heldOn.format('YYYY-MM-DD'),
      // Typed in Vietnam time, whatever the browser's zone.
      registrationClosesAt: new Date(`${d.closesOn.format('YYYY-MM-DD')}T${d.closesAt}:00+07:00`).toISOString(),
      maxGuests: d.maxGuests,
      slots: d.slots.map((s) => ({ startsAt: s.startsAt, endsAt: s.endsAt, capacity: s.capacity })),
    })),
    onSuccess: () => {
      message.success('Đã công bố ngày gia đình')
      qc.invalidateQueries({ queryKey: ['family-days'] })
      onClose()
    },
    onError,
    onSettled: () => {
      sending.current = false
      setDraft(null)
    },
  })
  const send = () => {
    if (sending.current) return
    sending.current = true
    post.mutate(draft!)
  }
  return (
    <>
      <Modal open title="Công bố ngày gia đình" okText="Tiếp tục" cancelText="Đóng" width={640} onOk={() => form.submit()} onCancel={onClose}>
        <Form form={form} layout="vertical" onFinish={setDraft} initialValues={{ maxGuests: 3 }}>
          <Form.Item name="title" label="Tên" rules={[{ required: true, whitespace: true, message: 'Nhập tên' }]}>
            <Input aria-label="Tên" maxLength={120} showCount />
          </Form.Item>
          <Form.Item name="area" label="Nơi tiếp" rules={[{ required: true, whitespace: true, message: 'Nhập nơi tiếp' }]}>
            <Input aria-label="Nơi tiếp" maxLength={200} />
          </Form.Item>
          <Form.Item name="note" label="Ghi chú" extra="Không ghi tên khách vào đây.">
            <Input.TextArea aria-label="Ghi chú" rows={2} maxLength={2000} showCount />
          </Form.Item>
          <Form.Item name="buildingIds" label="Tòa" rules={[{ required: true, message: 'Chọn ít nhất một tòa' }]}>
            <Checkbox.Group options={buildings.filter((b) => b.active !== false).map((b) => ({ value: b.id, label: b.code }))} />
          </Form.Item>
          <Flex gap={16} wrap>
            <Form.Item name="heldOn" label="Ngày tổ chức" rules={[{ required: true, message: 'Chọn ngày' }]}>
              <DatePicker aria-label="Ngày tổ chức" format="DD/MM/YYYY" />
            </Form.Item>
            <Form.Item name="closesOn" label="Hết hạn đăng ký" rules={[{ required: true, message: 'Chọn ngày' }]}>
              <DatePicker aria-label="Ngày hết hạn đăng ký" format="DD/MM/YYYY" />
            </Form.Item>
            <Form.Item name="closesAt" label="lúc" rules={timeRules}>
              <Input aria-label="Giờ hết hạn đăng ký" placeholder="17:00" maxLength={5} style={{ width: 90 }} />
            </Form.Item>
            <Form.Item name="maxGuests" label="Khách tối đa mỗi sinh viên" rules={[{ required: true, message: 'Nhập số khách' }]}>
              <InputNumber aria-label="Số khách tối đa mỗi sinh viên" min={1} max={10} precision={0} />
            </Form.Item>
          </Flex>
          <Typography.Text strong>Khung giờ</Typography.Text>
          <Form.List name="slots">
            {(fields, { add, remove }) => (
              <>
                {fields.map((f, i) => (
                  <Flex key={f.key} gap={8} align="start" wrap>
                    <Form.Item name={[f.name, 'startsAt']} rules={timeRules}>
                      <Input aria-label={`Khung ${i + 1} bắt đầu`} placeholder="09:00" maxLength={5} style={{ width: 90 }} />
                    </Form.Item>
                    <Form.Item name={[f.name, 'endsAt']} dependencies={[['slots', f.name, 'startsAt']]}
                      rules={[...timeRules, ({ getFieldValue }) => ({
                        validator: (_, end: string) => {
                          const start: string = getFieldValue(['slots', f.name, 'startsAt'])
                          return !HHMM.test(start ?? '') || !HHMM.test(end ?? '') || end > start
                            ? Promise.resolve() : Promise.reject(new Error('Kết thúc phải sau bắt đầu'))
                        },
                      })]}>
                      <Input aria-label={`Khung ${i + 1} kết thúc`} placeholder="11:00" maxLength={5} style={{ width: 90 }} />
                    </Form.Item>
                    <Form.Item name={[f.name, 'capacity']} rules={[{ required: true, message: 'Nhập số khách' }]}>
                      <InputNumber aria-label={`Khung ${i + 1} số khách`} placeholder="Số khách" min={1} max={5000} precision={0} style={{ width: 110 }} />
                    </Form.Item>
                    {fields.length > 1 && <Button type="link" danger onClick={() => remove(f.name)}>Bỏ</Button>}
                  </Flex>
                ))}
                <Button disabled={fields.length >= MAX_SLOTS} onClick={() => add()}>Thêm khung giờ</Button>
              </>
            )}
          </Form.List>
        </Form>
      </Modal>
      <Modal title="Công bố ngày này?" open={draft !== null} okText="Công bố" cancelText="Quay lại sửa" confirmLoading={post.isPending}
        onOk={send} onCancel={() => { if (!post.isPending) setDraft(null) }}>
        Sinh viên ở các tòa đã chọn nhận thông báo và đăng ký được ngay. Không sửa được sau khi công bố: sai thì phải hủy rồi tạo lại.
      </Modal>
    </>
  )
}
