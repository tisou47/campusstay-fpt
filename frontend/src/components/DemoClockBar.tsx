import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Form, InputNumber, Modal, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type ClockInfo, type JobReport } from '../api/types'
import { formatOffset, formatZoned } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { colors } from '../theme'

const JOB_LABEL: Record<string, string> = { HOLD_EXPIRY: 'Hết hạn giữ chỗ', TERM_STATUS: 'Trạng thái kỳ', AUDIT_CHECK: 'Kiểm tra nhật ký', ROOM_CHECK: 'Kiểm tra phòng' }

const reportText = (r: JobReport) =>
  r.items.length === 0
    ? ['Không có thay đổi nào.']
    : r.items.map((i) => `${JOB_LABEL[i.job] ?? i.job}${i.date ? ` (${i.date.split('-').reverse().join('/')})` : ''}: ${i.summary}`)

/**
 * Demo profile only (hidden otherwise): the business time, in the info colours of DESIGN.md. Staff who may travel in time get the buttons;
 * after each one the report shows and every cached query reloads.
 */
export function DemoClockBar({ editable }: { editable: boolean }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { modal } = App.useApp()
  const [custom, setCustom] = useState(false)
  const [form] = Form.useForm<{ days: number; hours: number }>()
  const { data: clock } = useQuery({
    queryKey: ['clock'],
    queryFn: () => api<ClockInfo>('/clock'),
    refetchInterval: 30_000,
  })
  const run = useMutation({
    mutationFn: (body: { hours?: number; days?: number } | null) =>
      body ? api<JobReport>('/demo/clock/advance', json('POST', body)) : api<JobReport>('/demo/jobs/run', { method: 'POST' }),
    onSuccess: (r) => {
      setCustom(false)
      qc.invalidateQueries()
      modal.info({
        title: 'Kết quả chạy tác vụ',
        content: reportText(r).map((line, i) => <div key={i}>{line}</div>),
      })
    },
    onError,
  })

  if (!clock?.demo) return null
  return (
    <div style={{ background: colors.infoBg, color: colors.info, padding: '6px 24px', display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 8 }}>
      <Typography.Text strong style={{ color: colors.info }}>
        Giờ demo: {formatZoned(clock.now, clock.zone)} ({clock.offsetSeconds !== 0 ? 'lệch ' : ''}{formatOffset(clock.offsetSeconds)})
      </Typography.Text>
      {editable && (
        <Space wrap size="small">
          <Button size="small" loading={run.isPending} onClick={() => run.mutate({ hours: 1 })}>+1 giờ</Button>
          <Button size="small" loading={run.isPending} onClick={() => run.mutate({ days: 1 })}>+1 ngày</Button>
          <Button size="small" loading={run.isPending} onClick={() => run.mutate({ days: 7 })}>+7 ngày</Button>
          <Button size="small" onClick={() => setCustom(true)}>Tùy chọn…</Button>
          <Button size="small" loading={run.isPending} onClick={() => run.mutate(null)}>Chạy tác vụ</Button>
        </Space>
      )}
      <Modal
        title="Tua thời gian"
        open={custom}
        okText="Tua"
        confirmLoading={run.isPending}
        onCancel={() => setCustom(false)}
        onOk={() => form.submit()}
      >
        <Typography.Paragraph type="secondary">Chỉ tua tới được, tối đa 400 ngày mỗi lần.</Typography.Paragraph>
        <Form form={form} layout="vertical" initialValues={{ days: 1, hours: 0 }} onFinish={(v) => run.mutate(v)}>
          <Space>
            <Form.Item name="days" label="Số ngày"><InputNumber min={0} max={400} /></Form.Item>
            <Form.Item name="hours" label="Số giờ"><InputNumber min={0} max={23} /></Form.Item>
          </Space>
          <button type="submit" hidden /> {/* Enter in a field submits */}
        </Form>
      </Modal>
    </div>
  )
}
