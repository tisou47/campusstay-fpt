import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Descriptions, Drawer, Form, Input, Modal, Space } from 'antd'
import dayjs from 'dayjs'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type TerminationDecision } from '../api/types'
import { vnTime } from '../lib/tasks'
import { TERMINATION_REASON, TERMINATION_STATUS } from '../lib/termination'
import { useApiError } from '../lib/useApiError'
import { StatusTag } from './ui/StatusTag'

/** One decision in full; the manager may still cancel it until the student checks out. */
export function TerminationDrawer({ decision, canCancel, onClose }: {
  decision: TerminationDecision | null; canCancel: boolean; onClose: () => void
}) {
  const [cancelling, setCancelling] = useState(false)
  const d = decision
  return (
    <Drawer open={d !== null} onClose={onClose} size="large" destroyOnHidden title={d && `${d.studentCode} — ${d.fullName}`}>
      {d && (
        <Space orientation="vertical" size="large" style={{ width: '100%' }}>
          {canCancel && (d.status === 'OPEN' || d.status === 'OVERDUE') && (
            <Button danger onClick={() => setCancelling(true)}>Hủy quyết định</Button>
          )}
          <Descriptions column={1} size="small" bordered items={[
            { key: 'status', label: 'Trạng thái', children: <StatusTag tone={TERMINATION_STATUS[d.status].tone}>{TERMINATION_STATUS[d.status].label}</StatusTag> },
            { key: 'room', label: 'Phòng', children: `${d.room} / ${d.bedLabel} · kỳ ${d.termName}` },
            { key: 'leaveBy', label: 'Rời trước hết ngày', children: dayjs(d.leaveBy).format('DD/MM/YYYY') },
            { key: 'reason', label: 'Lý do', children: TERMINATION_REASON[d.reason] },
            { key: 'note', label: 'Ghi chú', children: <span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{d.note}</span> },
            { key: 'by', label: 'Người ra quyết định', children: `${d.createdBy}, ${vnTime(d.createdAt)}` },
            ...(d.cancelledAt ? [
              { key: 'cancelledBy', label: 'Người hủy', children: `${d.cancelledBy}, ${vnTime(d.cancelledAt)}` },
              { key: 'why', label: 'Lý do hủy', children: <span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{d.cancelReason}</span> },
            ] : []),
          ]} />
          {/* key: a late answer must not close another decision opened since */}
          <CancelModal key={d.id} id={d.id} open={cancelling} onClose={() => setCancelling(false)} onDone={onClose} />
        </Space>
      )}
    </Drawer>
  )
}

function CancelModal({ id, open, onClose, onDone }: { id: number; open: boolean; onClose: () => void; onDone: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [form] = Form.useForm<{ reason: string }>()
  const cancel = useMutation({
    mutationFn: (v: { reason: string }) => api(`/admin/terminations/${id}/cancel`, json('POST', v)),
    onSuccess: () => { message.success('Đã hủy quyết định') },
    onError,
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ['terminations'] })
      qc.invalidateQueries({ queryKey: ['stays'] })
    },
  })
  return (
    <Modal title="Hủy quyết định này?" open={open} okText="Đồng ý hủy" cancelText="Đóng" okButtonProps={{ danger: true }}
      confirmLoading={cancel.isPending} onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      <Alert type="warning" showIcon style={{ marginBottom: 16 }}
        title="Sinh viên được ở tiếp. Đơn kỳ sau đã hủy không được khôi phục, sinh viên phải đăng ký lại." />
      <Form form={form} layout="vertical" preserve={false} onFinish={(v) => cancel.mutate(v, { onSuccess: () => { onClose(); onDone() } })}>
        <Form.Item name="reason" label="Lý do hủy"
          rules={[{ required: true, whitespace: true, min: 10, max: 500, transform: (v?: string) => v?.trim(), message: 'Lý do hủy phải dài 10–500 ký tự' }]}>
          <Input.TextArea aria-label="Lý do hủy" rows={3} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
