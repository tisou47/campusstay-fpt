import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, DatePicker, Empty, Flex, Form, Input, InputNumber, List, Modal, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type Credit, type Violation } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { useApiError } from '../lib/useApiError'
import { fmtDateTime } from '../pages/student/format'
import { colors } from '../theme'
import { DataTable } from './ui/DataTable'
import { QueryState } from './ui/QueryState'
import { StatusTag } from './ui/StatusTag'

const day = (iso: string) => dayjs(iso).format('DD/MM/YYYY')

/**
 * Lát 25: the credit score and its violations. With studentId, a dorm manager also records and cancels.
 * Without studentId the reader is the student (lát 29): the words say "bạn" and violations are a list that reads on a phone.
 */
export function CreditCard({ path, studentId }: { path: string; studentId?: number }) {
  const isManager = useHasRole('DORM_MANAGER')
  const forStudent = studentId === undefined
  const manage = !forStudent && isManager
  const credit = useQuery({ queryKey: ['credit', path], queryFn: () => api<Credit>(path) })
  const [recording, setRecording] = useState(false)
  const [cancelling, setCancelling] = useState<Violation | null>(null)

  return (
    <Card
      title="Điểm uy tín"
      extra={manage && <Button type="primary" onClick={() => setRecording(true)}>Ghi vi phạm</Button>}
    >
      <QueryState query={credit} errorText="Không tải được điểm uy tín.">
        {(c) => (
        <>
          {/* DESIGN.md 3: the score is a figure like a stat card's: 26px, tabular digits, its standing as a labelled tag. */}
          <Flex align="center" gap={12} wrap style={{ marginBottom: 16 }}>
            <span style={{ fontSize: 26, fontWeight: 700, lineHeight: 1.2, fontVariantNumeric: 'tabular-nums', color: c.score < c.minToRegister ? colors.error : undefined }}>
              {c.score} / {c.start}
            </span>
            {c.score < c.minToRegister
              ? <StatusTag tone="error">{forStudent
                ? `Điểm của bạn dưới mức tối thiểu ${c.minToRegister} nên chưa đăng ký được KTX`
                : `Điểm dưới mức tối thiểu ${c.minToRegister} để đăng ký`}</StatusTag>
              : <StatusTag tone="success">{forStudent
                ? `Bạn đủ điểm đăng ký ở KTX (tối thiểu ${c.minToRegister})`
                : `Đủ điểm đăng ký (tối thiểu ${c.minToRegister})`}</StatusTag>}
          </Flex>
          {c.violations.length === 0 ? (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={forStudent ? 'Bạn chưa có vi phạm nào.' : 'Chưa có vi phạm nào.'} />
          ) : forStudent ? (
            <List
              size="small"
              dataSource={c.violations}
              renderItem={(v) => (
                <List.Item key={v.id} style={{ display: 'block', paddingInline: 0 }}>
                  <div>{v.content}</div>
                  <Flex gap={8} wrap align="center" style={{ marginTop: 4, fontSize: 13 }}>
                    <Typography.Text type="secondary">{day(v.occurredOn)}</Typography.Text>
                    <Typography.Text strong style={{ fontVariantNumeric: 'tabular-nums' }}>−{v.points} điểm</Typography.Text>
                    {v.cancelled ? <StatusTag tone="neutral">Đã hủy</StatusTag> : <StatusTag tone="warning">Đang tính</StatusTag>}
                  </Flex>
                  {v.cancelled && (
                    <Typography.Text type="secondary" style={{ display: 'block', fontSize: 13 }}>
                      Hủy lúc {fmtDateTime(v.cancelledAt!)}: {v.cancelReason}
                    </Typography.Text>
                  )}
                </List.Item>
              )}
            />
          ) : (
            <DataTable<Violation>
              rowKey="id"
              size="small"
              pagination={false}
              dataSource={c.violations}
              columns={[
                { title: 'Ngày', dataIndex: 'occurredOn', render: day },
                { title: 'Nội dung', dataIndex: 'content', ellipsis: true },
                { title: 'Điểm trừ', dataIndex: 'points', align: 'right' },
                { title: 'Người ghi', dataIndex: 'recordedBy' },
                {
                  title: 'Trạng thái',
                  key: 'status',
                  render: (_: unknown, v: Violation) =>
                    v.cancelled ? (
                      <>
                        <StatusTag tone="neutral">Đã hủy</StatusTag>
                        <Typography.Text type="secondary" style={{ display: 'block', fontSize: 12 }}>
                          {v.cancelledBy} hủy lúc {fmtDateTime(v.cancelledAt!)}: {v.cancelReason}
                        </Typography.Text>
                      </>
                    ) : (
                      <StatusTag tone="warning">Đang tính</StatusTag>
                    ),
                },
                ...(manage
                  ? [{
                      title: '',
                      key: 'actions',
                      render: (_: unknown, v: Violation) =>
                        !v.cancelled && <Button size="small" danger onClick={() => setCancelling(v)}>Hủy</Button>,
                    }]
                  : []),
              ]}
            />
          )}
        </>
        )}
      </QueryState>
      {manage && (
        <>
          <RecordModal open={recording} studentId={studentId} path={path} onClose={() => setRecording(false)} />
          <CancelModal violation={cancelling} studentId={studentId} path={path} onClose={() => setCancelling(null)} />
        </>
      )}
    </Card>
  )
}

function useSave(path: string, onClose: () => void) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  return { onError, done: (text: string, credit: Credit) => {
    qc.setQueryData(['credit', path], credit)
    message.success(text)
    onClose()
  } }
}

function RecordModal({ open, studentId, path, onClose }: { open: boolean; studentId: number; path: string; onClose: () => void }) {
  const [form] = Form.useForm<{ occurredOn: Dayjs; content: string; points: number }>()
  const { onError, done } = useSave(path, onClose)
  const save = useMutation({
    mutationFn: (v: { occurredOn: Dayjs; content: string; points: number }) =>
      api<Credit>(`/admin/students/${studentId}/violations`,
        json('POST', { occurredOn: v.occurredOn.format('YYYY-MM-DD'), content: v.content, points: v.points })),
    onSuccess: (credit) => {
      form.resetFields()
      done('Đã ghi vi phạm', credit)
    },
    onError,
  })
  return (
    <Modal title="Ghi vi phạm" open={open} okText="Ghi" cancelText="Đóng" confirmLoading={save.isPending}
      onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Form.Item name="occurredOn" label="Ngày vi phạm" rules={[{ required: true, message: 'Chọn ngày vi phạm' }]}>
          <DatePicker format="DD/MM/YYYY" />
        </Form.Item>
        <Form.Item name="content" label="Nội dung"
          rules={[{ required: true, whitespace: true, min: 10, max: 500, message: 'Nội dung dài 10–500 ký tự' }]}>
          <Input.TextArea rows={3} showCount maxLength={500} />
        </Form.Item>
        <Form.Item name="points" label="Số điểm trừ" rules={[{ required: true, message: 'Nhập số điểm trừ (1–100)' }]}>
          <InputNumber min={1} max={100} precision={0} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function CancelModal({ violation, studentId, path, onClose }: { violation: Violation | null; studentId: number; path: string; onClose: () => void }) {
  const [reason, setReason] = useState('')
  // A reason typed for one violation must never carry over to another: clear it on every close.
  const close = () => {
    setReason('')
    onClose()
  }
  const { onError, done } = useSave(path, close)
  const save = useMutation({
    mutationFn: () => api<Credit>(`/admin/students/${studentId}/violations/${violation!.id}/cancel`, json('POST', { reason })),
    onSuccess: (credit) => done('Đã hủy vi phạm', credit),
    onError,
  })
  const ok = reason.trim().length >= 10 && reason.trim().length <= 500
  return (
    <Modal title="Hủy vi phạm" open={violation !== null} okText="Hủy vi phạm" cancelText="Đóng"
      okButtonProps={{ danger: true, disabled: !ok }} confirmLoading={save.isPending} onOk={() => save.mutate()} onCancel={close}>
      {violation && (
        <Typography.Paragraph>
          {day(violation.occurredOn)}: {violation.content} (trừ {violation.points} điểm)
        </Typography.Paragraph>
      )}
      <Input.TextArea rows={3} showCount maxLength={500} placeholder="Lý do hủy (10–500 ký tự)" value={reason}
        onChange={(e) => setReason(e.target.value)} />
    </Modal>
  )
}
