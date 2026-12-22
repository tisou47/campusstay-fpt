import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, DatePicker, Form, Input, Modal, Space, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { json, type LateCheckInRequest } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { outside, REASON_RULES } from '../components/LateRequestModal'
import { useBusinessDay } from '../components/StayModals'
import { DataTable } from '../components/ui/DataTable'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { useApiError } from '../lib/useApiError'
import { fmtDate } from './TermsPage'

const columns = [
  { title: 'MSSV', dataIndex: 'studentCode', width: 110 },
  { title: 'Họ tên', dataIndex: 'fullName', width: 170, ellipsis: true },
  { title: 'Phòng / giường', key: 'bed', width: 140, render: (_: unknown, r: LateCheckInRequest) => (r.room ? `${r.room} / ${r.bedLabel}` : '—') },
  { title: 'Hạn hiện tại', dataIndex: 'deadline', width: 110, render: fmtDate },
  { title: 'Xin đến', dataIndex: 'requestedOn', width: 100, render: fmtDate },
  { title: 'Lý do', dataIndex: 'reason', ellipsis: true },
  { title: 'Người ghi', dataIndex: 'createdByStudent', width: 120, render: (s: boolean) => (s ? 'Sinh viên' : 'Cán bộ ghi hộ') },
]

/** Lễ tân, "Nhận phòng muộn": requests waiting for the manager first, then those decided. */
export function LateCheckInTab() {
  const manager = useHasRole('DORM_MANAGER')
  const [approving, setApproving] = useState<LateCheckInRequest | null>(null)
  const [rejecting, setRejecting] = useState<LateCheckInRequest | null>(null)
  const pending = useQuery({ queryKey: ['late-checkins', 'PENDING'], queryFn: () => api<LateCheckInRequest[]>('/admin/late-checkins?status=PENDING') })
  const decided = useQuery({ queryKey: ['late-checkins', 'DECIDED'], queryFn: () => api<LateCheckInRequest[]>('/admin/late-checkins?status=DECIDED') })
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Typography.Title level={5} style={{ margin: 0 }}>Chờ duyệt</Typography.Title>
      <QueryState query={pending} errorText="Không tải được đơn xin nhận phòng muộn đang chờ.">
        {(data) => (
          <DataTable<LateCheckInRequest> rowKey="id" size="small" dataSource={data} pagination={false}
            locale={{ emptyText: 'Không có đơn nào chờ duyệt.' }}
            columns={[...columns, {
              title: '', key: 'actions', width: 150,
              render: (_: unknown, r) => manager && (
                <Space>
                  <Button size="small" type="primary" onClick={() => setApproving(r)}>Duyệt</Button>
                  <Button size="small" danger onClick={() => setRejecting(r)}>Từ chối</Button>
                </Space>
              ),
            }]} />
        )}
      </QueryState>
      <Typography.Title level={5} style={{ margin: 0 }}>Đã quyết định</Typography.Title>
      <QueryState query={decided} errorText="Không tải được đơn xin nhận phòng muộn đã quyết định.">
        {(data) => (
          <DataTable<LateCheckInRequest> rowKey="id" size="small" dataSource={data} pagination={false}
            locale={{ emptyText: 'Chưa có đơn nào được quyết định.' }}
            columns={[...columns, {
              title: 'Kết quả', key: 'result', width: 200,
              render: (_: unknown, r) => (r.status === 'APPROVED'
                ? <StatusTag tone="success">Duyệt tới {fmtDate(r.approvedOn)}</StatusTag>
                : <span title={r.decisionNote ?? ''}><StatusTag tone="error">Từ chối</StatusTag> {r.decisionNote}</span>),
            }]} />
        )}
      </QueryState>
      {manager && (
        <>
          <ApproveModal request={approving} onClose={() => setApproving(null)} />
          <RejectModal request={rejecting} onClose={() => setRejecting(null)} />
        </>
      )}
    </Space>
  )
}

function useDecide(onClose: () => void) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  return useMutation({
    mutationFn: ({ id, action, body }: { id: number; action: 'approve' | 'reject'; body: object }) =>
      api(`/admin/late-checkins/${id}/${action}`, json('POST', body)),
    onSuccess: () => {
      message.success('Đã lưu quyết định')
      qc.invalidateQueries({ queryKey: ['late-checkins'] })
      qc.invalidateQueries({ queryKey: ['stays'] })
      onClose()
    },
    onError,
  })
}

/** Approve until the day asked for, or another day after the current deadline, not before today, not past the limit. */
function ApproveModal({ request, onClose }: { request: LateCheckInRequest | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const today = useBusinessDay()
  const decide = useDecide(onClose)
  useEffect(() => {
    if (request) form.setFieldsValue({ until: dayjs(request.requestedOn) })
  }, [request, form])
  const dayAfter = request?.deadline ? dayjs(request.deadline).add(1, 'day').format('YYYY-MM-DD') : null
  const from = today && dayAfter && today > dayAfter ? today : dayAfter
  return (
    <Modal title={`Duyệt đơn của ${request?.fullName ?? ''}`} open={request !== null} onCancel={onClose} onOk={() => form.submit()}
      confirmLoading={decide.isPending} okText="Duyệt" forceRender>
      <Form form={form} layout="vertical"
        onFinish={(v: { until: Dayjs }) => decide.mutate({ id: request!.id, action: 'approve', body: { until: v.until.format('YYYY-MM-DD') } })}>
        <Form.Item name="until" label="Giữ giường tới hết ngày" rules={[{ required: true, message: 'Chọn ngày' }]}>
          <DatePicker format="DD/MM/YYYY" disabledDate={outside(from, request?.latest ?? null)} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

function RejectModal({ request, onClose }: { request: LateCheckInRequest | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const decide = useDecide(onClose)
  useEffect(() => {
    if (request) form.resetFields()
  }, [request, form])
  return (
    <Modal title={`Từ chối đơn của ${request?.fullName ?? ''}`} open={request !== null} onCancel={onClose} onOk={() => form.submit()}
      confirmLoading={decide.isPending} okText="Từ chối" okButtonProps={{ danger: true }} forceRender>
      <Typography.Paragraph type="secondary">Sinh viên nhận được lý do này. Quyết định là cuối cùng.</Typography.Paragraph>
      <Form form={form} layout="vertical"
        onFinish={(v: { note: string }) => decide.mutate({ id: request!.id, action: 'reject', body: { note: v.note.trim() } })}>
        <Form.Item name="note" label="Lý do từ chối" rules={REASON_RULES}>
          <Input.TextArea rows={4} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
