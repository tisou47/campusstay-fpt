import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, DatePicker, Form, Input, InputNumber, Modal, Select } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { api } from '../api/client'
import { json, type CheckRepeat, type CheckSchedule, type CheckScope } from '../api/types'
import { CHECK_REPEAT, CHECK_SCOPE, options } from '../lib/roomCheck'
import { useApiError } from '../lib/useApiError'
import { useCatalogs } from '../pages/RoomFormModal'
import { useBusinessDay } from './StayModals'

interface Draft {
  name: string
  buildingId: number
  scope: CheckScope
  repeat: CheckRepeat
  startOn: Dayjs
  days: number
}

/** The students hear a day ahead, so nothing starts today. */
function useBeforeTomorrow() {
  const today = useBusinessDay()
  return (d: Dayjs) => today !== null && !d.isAfter(dayjs(today), 'day')
}

/** Creates a schedule, or edits one (all but its building). */
export function CheckScheduleModal({ open, schedule, onClose }: { open: boolean; schedule: CheckSchedule | null; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const { buildings } = useCatalogs()
  const tooEarly = useBeforeTomorrow()
  const [form] = Form.useForm<Draft>()
  const save = useMutation({
    mutationFn: (d: Draft) => {
      const body = { name: d.name, buildingId: d.buildingId, scope: d.scope, repeat: d.repeat, startOn: d.startOn.format('YYYY-MM-DD'), days: d.days }
      return api<CheckSchedule>(schedule ? `/admin/check-schedules/${schedule.id}` : '/admin/check-schedules', json(schedule ? 'PUT' : 'POST', body))
    },
    onSuccess: () => {
      message.success(schedule ? 'Đã lưu lịch' : 'Đã tạo lịch')
      onClose()
    },
    onError,
    onSettled: () => qc.invalidateQueries({ queryKey: ['check-schedules'] }),
  })
  return (
    <Modal title={schedule ? 'Sửa lịch kiểm tra' : 'Tạo lịch kiểm tra'} open={open} okText="Lưu" cancelText="Đóng" confirmLoading={save.isPending}
      onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      <Form form={form} layout="vertical" preserve={false} onFinish={(d) => save.mutate(d)}
        initialValues={schedule ? { ...schedule, startOn: dayjs(schedule.firstOn) } : { scope: 'ALL', repeat: 'ONCE', days: 5 }}>
        <Form.Item name="name" label="Tên lịch" rules={[{ required: true, whitespace: true, message: 'Nhập tên lịch' }, { min: 3, message: 'Tên lịch phải dài ít nhất 3 ký tự' }]}>
          <Input aria-label="Tên lịch" maxLength={100} />
        </Form.Item>
        <Form.Item name="buildingId" label="Tòa" rules={[{ required: true, message: 'Chọn tòa' }]} extra={schedule && 'Muốn kiểm tòa khác thì tạo lịch mới.'}>
          <Select aria-label="Tòa" disabled={schedule !== null} options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
        </Form.Item>
        <Form.Item name="scope" label="Nhóm phòng">
          <Select aria-label="Nhóm phòng" options={options(CHECK_SCOPE)} />
        </Form.Item>
        <Form.Item name="repeat" label="Lặp lại">
          <Select aria-label="Lặp lại" options={options(CHECK_REPEAT)} />
        </Form.Item>
        <Form.Item name="startOn" label="Ngày bắt đầu" rules={[{ required: true, message: 'Chọn ngày bắt đầu' }]}
          extra="Sớm nhất là ngày mai. Sinh viên trong phòng được báo trước 1 ngày; lịch bắt đầu ngày mai thì báo ngay khi lưu.">
          <DatePicker format="DD/MM/YYYY" disabledDate={tooEarly} />
        </Form.Item>
        <Form.Item name="days" label="Số ngày làm" rules={[{ required: true, message: 'Nhập số ngày' }]} style={{ marginBottom: 0 }}>
          <InputNumber aria-label="Số ngày làm" min={1} max={30} precision={0} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

/** A paused schedule whose day went by starts again from a new one. */
export function ResumeModal({ schedule, onClose, onPick, busy }: {
  schedule: CheckSchedule | null; onClose: () => void; onPick: (startOn: string) => void; busy: boolean
}) {
  const tooEarly = useBeforeTomorrow()
  const [form] = Form.useForm<{ startOn: Dayjs }>()
  return (
    <Modal title="Chạy lại lịch" open={schedule !== null} okText="Chạy lại" cancelText="Đóng" confirmLoading={busy}
      onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      <Form form={form} layout="vertical" preserve={false} onFinish={(v) => onPick(v.startOn.format('YYYY-MM-DD'))}>
        <Form.Item name="startOn" label="Ngày mở đợt đã qua. Chọn ngày bắt đầu mới:" rules={[{ required: true, message: 'Chọn ngày bắt đầu' }]}>
          <DatePicker format="DD/MM/YYYY" disabledDate={tooEarly} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
