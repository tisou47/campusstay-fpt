import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, DatePicker, Form, Input, Modal, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useEffect } from 'react'
import { api } from '../api/client'
import { json, type LateCheckIn } from '../api/types'
import { useApiError } from '../lib/useApiError'

/** Days outside [from, to] (YYYY-MM-DD, either may be null) cannot be picked. */
export const outside = (from: string | null, to: string | null) => (d: Dayjs) => {
  const day = d.format('YYYY-MM-DD')
  return (!!from && day < from) || (!!to && day > to)
}

export const REASON_RULES = [
  { required: true, whitespace: true, message: 'Nhập lý do' },
  { min: 10, message: 'Ít nhất 10 ký tự' },
  { max: 500, message: 'Nhiều nhất 500 ký tự' },
]

/**
 * Ask to check in late: a reason and the day of arrival within the booking's limits. `path` is /me/late-checkin for the
 * student, /admin/late-checkins when the desk writes it down for them.
 */
export function LateRequestModal({ target, path, onClose }: {
  target: { bookingId: number; lateCheckIn: LateCheckIn } | null
  path: string
  onClose: () => void
}) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  useEffect(() => {
    if (target) form.resetFields()
  }, [target, form])

  const send = useMutation({
    mutationFn: (v: { requestedOn: Dayjs; reason: string }) =>
      api(path, json('POST', { bookingId: target!.bookingId, reason: v.reason.trim(), requestedOn: v.requestedOn.format('YYYY-MM-DD') })),
    onSuccess: () => {
      message.success('Đã gửi đơn xin nhận phòng muộn')
      qc.invalidateQueries({ queryKey: ['stays'] })
      qc.invalidateQueries({ queryKey: ['me', 'stays'] })
      qc.invalidateQueries({ queryKey: ['late-checkins'] })
      onClose()
    },
    onError,
  })

  const limits = target?.lateCheckIn
  return (
    <Modal title="Xin nhận phòng muộn" open={target !== null} onCancel={onClose} onOk={() => form.submit()}
      confirmLoading={send.isPending} okText="Gửi đơn" forceRender>
      <Typography.Paragraph>
        Mỗi kỳ chỉ xin được một lần, kể cả khi bị từ chối. Quản lý KTX duyệt; trong lúc chờ, giường vẫn được giữ tới hết ngày xin.
      </Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={(v) => send.mutate(v)}>
        <Form.Item name="requestedOn" label="Ngày dự kiến đến" rules={[{ required: true, message: 'Chọn ngày' }]}
          extra={limits?.earliest && limits.latest ? `Từ ${dayjs(limits.earliest).format('DD/MM/YYYY')} đến ${dayjs(limits.latest).format('DD/MM/YYYY')}` : undefined}>
          <DatePicker format="DD/MM/YYYY" disabledDate={outside(limits?.earliest ?? null, limits?.latest ?? null)}
            defaultPickerValue={limits?.earliest ? dayjs(limits.earliest) : undefined} />
        </Form.Item>
        <Form.Item name="reason" label="Lý do" rules={REASON_RULES}>
          <Input.TextArea rows={4} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
