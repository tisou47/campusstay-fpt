import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Descriptions, Form, Input, Modal, Space, Typography } from 'antd'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { json, type ErasureRequest } from '../api/types'
import { REASON_RULES } from '../components/LateRequestModal'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { useApiError } from '../lib/useApiError'
import { fmtDateTime } from './TermsPage'

const Blockers = ({ list }: { list: string[] }) => (
  <ul style={{ margin: 0, paddingLeft: 18 }}>{list.map((b) => <li key={b}>{b}</li>)}</ul>
)

const columns = [
  { title: 'MSSV', dataIndex: 'studentCode', width: 110 },
  { title: 'Họ tên', dataIndex: 'fullName', width: 170, ellipsis: true },
  { title: 'Gửi lúc', dataIndex: 'requestedAt', width: 140, render: fmtDateTime },
  { title: 'Lý do', dataIndex: 'reason', ellipsis: true, render: (r: string | null) => r ?? '—' },
]

/** Quản lý KTX: students' requests to erase their data, waiting ones first, then those decided. */
export function ErasureRequestsPage() {
  const [approving, setApproving] = useState<ErasureRequest | null>(null)
  const [rejecting, setRejecting] = useState<ErasureRequest | null>(null)
  const pending = useQuery({ queryKey: ['erasure-requests', 'PENDING'], queryFn: () => api<ErasureRequest[]>('/admin/erasure-requests?status=PENDING') })
  const decided = useQuery({ queryKey: ['erasure-requests', 'DECIDED'], queryFn: () => api<ErasureRequest[]>('/admin/erasure-requests?status=DECIDED') })
  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <PageHeader title="Yêu cầu xóa dữ liệu" />
      <Typography.Paragraph type="secondary" style={{ margin: 0 }}>
        Duyệt thì họ tên, email, khảo sát và số tài khoản của sinh viên bị xóa, tài khoản bị khóa. Hóa đơn, lượt ở, ảnh và nhật ký vẫn giữ kèm MSSV.
      </Typography.Paragraph>
      <Typography.Title level={5} style={{ margin: 0 }}>Chờ duyệt</Typography.Title>
      <QueryState query={pending} errorText="Không tải được yêu cầu xóa dữ liệu đang chờ.">
        {(data) => (
          <DataTable<ErasureRequest> rowKey="id" size="small" dataSource={data} pagination={false}
            locale={{ emptyText: 'Không có yêu cầu nào chờ duyệt.' }}
            columns={[...columns, {
              title: 'Chưa xóa được vì', key: 'blockers', width: 220,
              render: (_: unknown, r) => (r.blockers.length ? <Blockers list={r.blockers} /> : '—'),
            }, {
              title: '', key: 'actions', width: 150,
              render: (_: unknown, r) => (
                <Space>
                  <Button size="small" type="primary" disabled={r.blockers.length > 0} onClick={() => setApproving(r)}>Duyệt</Button>
                  <Button size="small" danger onClick={() => setRejecting(r)}>Từ chối</Button>
                </Space>
              ),
            }]} />
        )}
      </QueryState>
      <Typography.Title level={5} style={{ margin: 0 }}>Đã quyết định</Typography.Title>
      <QueryState query={decided} errorText="Không tải được yêu cầu xóa dữ liệu đã quyết định.">
        {(data) => (
          <DataTable<ErasureRequest> rowKey="id" size="small" dataSource={data} pagination={false}
            locale={{ emptyText: 'Chưa có yêu cầu nào được quyết định.' }}
            columns={[...columns, {
              title: 'Kết quả', key: 'result', width: 240,
              render: (_: unknown, r) => (
                <span title={r.note ?? ''}>
                  {r.status === 'COMPLETED' ? <StatusTag tone="success">Đã ẩn danh</StatusTag> : <StatusTag tone="error">Từ chối</StatusTag>} {r.note}
                </span>
              ),
            }, { title: 'Người quyết định', dataIndex: 'decidedBy', width: 170, ellipsis: true }]} />
        )}
      </QueryState>
      <ApproveModal request={approving} onClose={() => setApproving(null)} />
      <RejectModal request={rejecting} onClose={() => setRejecting(null)} />
    </Space>
  )
}

function useDecide(onClose: () => void) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  return useMutation({
    mutationFn: ({ id, action, body }: { id: number; action: 'approve' | 'reject'; body: object }) =>
      api(`/admin/erasure-requests/${id}/${action}`, json('POST', body)),
    onSuccess: () => {
      message.success('Đã lưu quyết định')
      qc.invalidateQueries({ queryKey: ['erasure-requests'] })
      qc.invalidateQueries({ queryKey: ['students'] })
      onClose()
    },
    onError,
  })
}

/** Erasing cannot be undone: the manager sees who and why in full before confirming. */
function ApproveModal({ request, onClose }: { request: ErasureRequest | null; onClose: () => void }) {
  const decide = useDecide(onClose)
  return (
    <Modal title="Duyệt yêu cầu xóa dữ liệu" open={request !== null} onCancel={onClose} okText="Duyệt và ẩn danh"
      okButtonProps={{ danger: true }} confirmLoading={decide.isPending}
      onOk={() => decide.mutate({ id: request!.id, action: 'approve', body: {} })}>
      {request && (
        <Descriptions column={1} size="small">
          <Descriptions.Item label="MSSV">{request.studentCode}</Descriptions.Item>
          <Descriptions.Item label="Họ tên">{request.fullName}</Descriptions.Item>
          <Descriptions.Item label="Lý do">
            <span style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{request.reason ?? '—'}</span>
          </Descriptions.Item>
        </Descriptions>
      )}
      <Typography.Paragraph type="danger" style={{ marginTop: 12 }}>
        Họ tên, email, khảo sát và số tài khoản sẽ bị xóa, tài khoản bị khóa và không khôi phục được.
      </Typography.Paragraph>
    </Modal>
  )
}

function RejectModal({ request, onClose }: { request: ErasureRequest | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const decide = useDecide(onClose)
  useEffect(() => {
    if (request) form.resetFields()
  }, [request, form])
  return (
    <Modal title={`Từ chối yêu cầu của ${request?.fullName ?? ''}`} open={request !== null} onCancel={onClose} onOk={() => form.submit()}
      confirmLoading={decide.isPending} okText="Từ chối" okButtonProps={{ danger: true }} forceRender>
      <Typography.Paragraph type="secondary">Sinh viên nhận được lý do này và có thể gửi lại sau.</Typography.Paragraph>
      <Form form={form} layout="vertical"
        onFinish={(v: { note: string }) => decide.mutate({ id: request!.id, action: 'reject', body: { note: v.note.trim() } })}>
        <Form.Item name="note" label="Lý do từ chối" rules={REASON_RULES}>
          <Input.TextArea rows={4} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
