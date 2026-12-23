import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Descriptions, Drawer, Form, Input, Modal, Select, Space } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { StatusTag, toneFor } from '../components/ui/StatusTag'
import { useState } from 'react'
import { api } from '../api/client'
import {
  APPLICATION_STATUS,
  APPLICATION_TYPE,
  GENDER_LABEL,
  json,
  type Application,
  type PageResult,
  type QuotaRow,
} from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { formatVnd } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { AssignModal } from './AllocationTab'
import { genderOptions } from './RoomFormModal'
import { fmtDateTime } from './TermsPage'

const statusOptions = Object.entries(APPLICATION_STATUS).map(([value, s]) => ({ value, label: s.label }))
const typeOptions = Object.entries(APPLICATION_TYPE).map(([value, label]) => ({ value, label }))
const cancellable = (a: Application) => a.status === 'PENDING_PAYMENT' || a.status === 'PAID_WAITING_ALLOCATION'

export function ApplicationsTab({ termId }: { termId: number }) {
  const canCancel = useHasRole('DORM_MANAGER')
  const qc = useQueryClient()
  const [filters, setFilters] = useState<Record<string, string | undefined>>({})
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState<Application | null>(null)
  const [cancelling, setCancelling] = useState<Application | null>(null)
  const [assigning, setAssigning] = useState<Application | null>(null)
  const set = (patch: Record<string, string | undefined>) => {
    setFilters({ ...filters, ...patch })
    setPage(0)
  }

  const params = new URLSearchParams({ page: String(page), size: '50' })
  Object.entries(filters).forEach(([k, v]) => v && params.set(k, v))
  const { data, isLoading } = useQuery({
    queryKey: ['terms', termId, 'applications', params.toString()],
    queryFn: () => api<PageResult<Application>>(`/admin/terms/${termId}/applications?${params}`),
  })
  const { data: quota } = useQuery({
    queryKey: ['terms', termId, 'quota'],
    queryFn: () => api<QuotaRow[]>(`/admin/terms/${termId}/quota`),
  })
  // Dòng 20: the drawer shows the row as the list has it now; a row gone from this page keeps its last known state.
  const shown = (open && data?.items.find((a) => a.id === open.id)) || open
  const roomTypeOptions = [...new Map((quota ?? []).map((q) => [q.roomTypeId, { value: String(q.roomTypeId), label: q.roomTypeCode }])).values()]

  return (
    <>
      <Space wrap style={{ marginBottom: 16 }}>
        <Input.Search allowClear placeholder="MSSV, họ tên" style={{ width: 220 }} onSearch={(v) => set({ q: v })} />
        <Select allowClear placeholder="Trạng thái" style={{ width: 230 }} options={statusOptions} onChange={(v) => set({ status: v })} />
        <Select allowClear placeholder="Loại đơn" style={{ width: 140 }} options={typeOptions} onChange={(v) => set({ type: v })} />
        <Select allowClear placeholder="Loại phòng" style={{ width: 140 }} options={roomTypeOptions} onChange={(v) => set({ roomTypeId: v })} />
        <Select allowClear placeholder="Giới tính" style={{ width: 120 }} options={genderOptions} onChange={(v) => set({ gender: v })} />
      </Space>
      <DataTable
        rowKey="id"
        size="small"
        loading={isLoading}
        dataSource={data?.items}
        onRow={(a) => ({ onClick: () => setOpen(a), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: 50, total: data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        columns={[
          { title: 'MSSV', dataIndex: 'studentCode' },
          { title: 'Họ tên', dataIndex: 'fullName' },
          { title: 'Giới tính', dataIndex: 'gender', render: (g: Application['gender']) => GENDER_LABEL[g] },
          { title: 'Loại đơn', dataIndex: 'type', render: (t: Application['type']) => APPLICATION_TYPE[t] },
          { title: 'Loại phòng', dataIndex: 'roomTypeCode' },
          { title: 'Giường cũ', dataIndex: 'bedLabel', render: (b: string | null) => b ?? '—' },
          { title: 'Nhóm', dataIndex: 'groupCode', render: (c: string | null) => c ?? '—' },
          { title: 'Trạng thái', dataIndex: 'status', render: (s: Application['status']) => <StatusTag tone={toneFor(APPLICATION_STATUS[s].color)}>{APPLICATION_STATUS[s].label}</StatusTag> },
          { title: 'Hạn giữ chỗ', dataIndex: 'holdExpiresAt', render: fmtDateTime },
          ...(canCancel
            ? [{
                title: '',
                key: 'cancel',
                render: (_: unknown, a: Application) =>
                  cancellable(a) && (
                    <Space>
                      {a.status === 'PAID_WAITING_ALLOCATION' && (
                        <Button size="small" onClick={(e) => { e.stopPropagation(); setAssigning(a) }}>Xếp tay</Button>
                      )}
                      <Button size="small" danger onClick={(e) => { e.stopPropagation(); setCancelling(a) }}>Hủy</Button>
                    </Space>
                  ),
              }]
            : []),
        ]}
      />
      <Drawer title={shown ? `Đơn #${shown.id} — ${shown.fullName}` : ''} open={open !== null} onClose={() => setOpen(null)} size={480}>
        {shown && (
          <Descriptions column={1} size="small" bordered>
            <Descriptions.Item label="MSSV">{shown.studentCode}</Descriptions.Item>
            <Descriptions.Item label="Họ tên">{shown.fullName}</Descriptions.Item>
            <Descriptions.Item label="Giới tính">{GENDER_LABEL[shown.gender]}</Descriptions.Item>
            <Descriptions.Item label="Loại đơn">{APPLICATION_TYPE[shown.type]}</Descriptions.Item>
            <Descriptions.Item label="Loại phòng">{shown.roomTypeCode} — {shown.roomTypeName}</Descriptions.Item>
            <Descriptions.Item label="Giá">{shown.price != null ? formatVnd(shown.price) : '—'}</Descriptions.Item>
            <Descriptions.Item label="Giường cũ">{shown.bedLabel ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="Mã nhóm">{shown.groupCode ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="Trạng thái"><StatusTag tone={toneFor(APPLICATION_STATUS[shown.status].color)}>{APPLICATION_STATUS[shown.status].label}</StatusTag></Descriptions.Item>
            <Descriptions.Item label="Tạo lúc">{fmtDateTime(shown.createdAt)}</Descriptions.Item>
            <Descriptions.Item label="Hạn giữ chỗ">{fmtDateTime(shown.holdExpiresAt)}</Descriptions.Item>
            <Descriptions.Item label="Thanh toán lúc">{fmtDateTime(shown.paidAt)}</Descriptions.Item>
            {shown.cancelledAt && <Descriptions.Item label="Hủy lúc">{fmtDateTime(shown.cancelledAt)}</Descriptions.Item>}
            {shown.cancelReason && <Descriptions.Item label="Lý do hủy">{shown.cancelReason}</Descriptions.Item>}
          </Descriptions>
        )}
      </Drawer>
      <AssignModal
        target={assigning && { applicationId: assigning.id }}
        name={assigning ? `${assigning.fullName} (${assigning.studentCode})` : ''}
        onClose={() => setAssigning(null)}
        onDone={() => {
          setAssigning(null)
          qc.invalidateQueries({ queryKey: ['terms', termId] })
          qc.invalidateQueries({ queryKey: ['allocation-batches'] })
          qc.invalidateQueries({ queryKey: ['assignable-beds'] })
        }}
      />
      <CancelModal application={cancelling} termId={termId} onClose={() => setCancelling(null)} />
    </>
  )
}

function CancelModal({ application, termId, onClose }: { application: Application | null; termId: number; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { notification } = App.useApp()
  const [form] = Form.useForm<{ reason: string }>()
  const cancel = useMutation({
    mutationFn: (reason: string) =>
      api<{ application: Application; refundRequired: boolean }>(`/admin/applications/${application!.id}/cancel`, json('POST', { reason })),
    onSuccess: (r) => {
      if (r.refundRequired) {
        notification.warning({ title: 'Đã hủy đơn đã thanh toán: cần hoàn tiền thủ công cho sinh viên.' })
      } else {
        notification.success({ title: 'Đã hủy đơn' })
      }
      qc.invalidateQueries({ queryKey: ['terms', termId] })
      onClose()
    },
    onError,
  })
  return (
    <Modal
      title={application ? `Hủy đơn của ${application.fullName} (${application.studentCode})` : ''}
      open={application !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      okText="Hủy đơn"
      okButtonProps={{ danger: true }}
      confirmLoading={cancel.isPending}
      destroyOnHidden
    >
      {application?.status === 'PAID_WAITING_ALLOCATION' && (
        <Alert style={{ marginBottom: 16 }} type="warning" showIcon title="Đơn này đã thanh toán: sau khi hủy cần hoàn tiền thủ công." />
      )}
      <Form form={form} layout="vertical" onFinish={(v) => cancel.mutate(v.reason)}>
        <Form.Item name="reason" label="Lý do hủy" rules={[{ required: true, whitespace: true, message: 'Cần nhập lý do' }]}>
          <Input.TextArea rows={3} maxLength={500} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
