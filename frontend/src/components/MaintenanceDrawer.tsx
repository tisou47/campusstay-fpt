import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Descriptions, Drawer, Input, Modal, Select, Space, Tag, Timeline, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type MaintenanceDetail } from '../api/types'
import { categoryLabel, eventLabel, reporterText, statusLabel, statusTone } from '../lib/maintenance'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { PhotoThumbs } from './PhotoThumbs'
import { QueryState } from './ui/QueryState'
import { StatusTag } from './ui/StatusTag'

type TextAction = { path: 'notes' | 'resolve' | 'not-damaged' | 'cancel'; field: 'note' | 'reason'; title: string; label: string; done: string; hint?: string }

const TEXT_ACTIONS: Record<'NOTE' | 'RESOLVE' | 'NOT_DAMAGED' | 'CANCEL', TextAction> = {
  NOTE: { path: 'notes', field: 'note', title: 'Ghi chú', label: 'Nội dung ghi chú', done: 'Đã lưu ghi chú', hint: 'Sinh viên xem được ghi chú này.' },
  RESOLVE: { path: 'resolve', field: 'note', title: 'Đã sửa xong', label: 'Kết quả sửa chữa', done: 'Đã báo sinh viên xác nhận' },
  NOT_DAMAGED: { path: 'not-damaged', field: 'reason', title: 'Không hỏng', label: 'Lý do không hỏng', done: 'Đã hủy phiếu', hint: 'Phiếu sẽ bị hủy và sinh viên xem được lý do.' },
  CANCEL: { path: 'cancel', field: 'reason', title: 'Hủy phiếu', label: 'Lý do hủy', done: 'Đã hủy phiếu', hint: 'Tình trạng món trong sổ tài sản không đổi.' },
}

/** One ticket for the dorm staff: what was reported, its history, and the buttons the backend allows (spec 2026-12-22 §4). */
export function MaintenanceDrawer({ id, onClose }: { id: number | null; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [text, setText] = useState<TextAction | null>(null)
  const [value, setValue] = useState('')
  const [tried, setTried] = useState(false)
  const [assigning, setAssigning] = useState(false)
  const [assignee, setAssignee] = useState<number>()

  const detail = useQuery({
    queryKey: ['maintenance', 'detail', id],
    queryFn: () => api<MaintenanceDetail>(`/admin/maintenance-requests/${id}`),
    enabled: id !== null,
  })
  const canAssign = detail.data?.actions.includes('ASSIGN') ?? false
  const assignees = useQuery({
    queryKey: ['maintenance', 'assignees'],
    queryFn: () => api<{ id: number; email: string }[]>('/admin/maintenance-requests/assignees'),
    enabled: canAssign,
  })
  const act = useMutation({
    mutationFn: ({ path, body }: { path: string; body?: unknown; done: string }) =>
      api<MaintenanceDetail>(`/admin/maintenance-requests/${id}/${path}`, json('POST', body)),
    onSuccess: (_, v) => {
      message.success(v.done)
      setText(null)
      setAssigning(false)
    },
    onError,
    // A refused action too: the ticket changed under us, so the buttons must follow it.
    onSettled: () => qc.invalidateQueries({ queryKey: ['maintenance'] }),
  })

  const openText = (a: TextAction) => {
    setValue('')
    setTried(false)
    setText(a)
  }
  const blank = tried && value.trim() === ''

  return (
    <Drawer open={id !== null} onClose={onClose} size="large" destroyOnHidden
      title={detail.data ? `${detail.data.request.code} — ${detail.data.request.roomLabel}` : 'Phiếu sửa chữa'}>
      <QueryState query={detail} errorText="Không tải được phiếu sửa chữa.">
        {(d) => (
          <Space orientation="vertical" size="large" style={{ width: '100%' }}>
            <Space wrap>
              {d.actions.includes('TAKE') && (
                <Button type="primary" loading={act.isPending} onClick={() => act.mutate({ path: 'take', done: 'Bạn đã nhận phiếu' })}>
                  Nhận việc
                </Button>
              )}
              {d.actions.includes('RESOLVE') && <Button type="primary" onClick={() => openText(TEXT_ACTIONS.RESOLVE)}>Đã sửa xong</Button>}
              {d.actions.includes('CONFIRM_DAMAGE') && (
                <Button loading={act.isPending} onClick={() => act.mutate({ path: 'confirm-damage', done: 'Đã ghi món bị hỏng vào sổ tài sản' })}>
                  Xác nhận hỏng
                </Button>
              )}
              {d.actions.includes('NOT_DAMAGED') && <Button onClick={() => openText(TEXT_ACTIONS.NOT_DAMAGED)}>Không hỏng</Button>}
              {d.actions.includes('ASSIGN') && <Button onClick={() => { setAssignee(d.request.assigneeId ?? undefined); setAssigning(true) }}>Giao việc</Button>}
              {d.actions.includes('NOTE') && <Button onClick={() => openText(TEXT_ACTIONS.NOTE)}>Ghi chú</Button>}
              {d.actions.includes('CANCEL') && <Button danger onClick={() => openText(TEXT_ACTIONS.CANCEL)}>Hủy phiếu</Button>}
            </Space>
            <Descriptions column={1} size="small" bordered>
              <Descriptions.Item label="Trạng thái"><StatusTag tone={statusTone(d.request.status)}>{statusLabel(d.request.status)}</StatusTag></Descriptions.Item>
              <Descriptions.Item label="Loại">
                {categoryLabel(d.request.category)} {d.request.urgency === 'URGENT' && <Tag color="red">Khẩn</Tag>}
              </Descriptions.Item>
              {d.request.assetId && <Descriptions.Item label="Món bị hỏng">{d.request.assetName} · {d.request.assetCode}</Descriptions.Item>}
              <Descriptions.Item label="Người báo">{reporterText(d.request)}</Descriptions.Item>
              {d.request.checkRunCode && <Descriptions.Item label="Đợt kiểm tra phòng">{d.request.checkRunCode}</Descriptions.Item>}
              <Descriptions.Item label="Báo lúc">{vnTime(d.request.createdAt)}</Descriptions.Item>
              <Descriptions.Item label="Người giữ">
                {d.request.assigneeEmail == null ? 'Chưa có' : d.request.status === 'OPEN' ? `${d.request.assigneeEmail} (chưa nhận)` : d.request.assigneeEmail}
              </Descriptions.Item>
              <Descriptions.Item label="Cho phép vào phòng khi vắng mặt">{d.staffMayEnter ? 'Có' : 'Không'}</Descriptions.Item>
              {d.request.status === 'RESOLVED' && d.request.confirmBy && <Descriptions.Item label="Hạn sinh viên xác nhận">{vnTime(d.request.confirmBy)}</Descriptions.Item>}
            </Descriptions>
            <div>
              <Typography.Title level={5}>Mô tả</Typography.Title>
              <Typography.Paragraph style={{ whiteSpace: 'pre-wrap' }}>{d.request.description}</Typography.Paragraph>
              {d.photoIds.length > 0 ? <PhotoThumbs ids={d.photoIds} /> : <Typography.Text type="secondary">Không có ảnh.</Typography.Text>}
            </div>
            <div>
              <Typography.Title level={5}>Lịch sử</Typography.Title>
              <Timeline items={d.events.map((e) => ({
                children: (
                  <>
                    <Typography.Text strong>{eventLabel(e.kind)}</Typography.Text>{' '}
                    <Typography.Text type="secondary">— {e.actorLabel}, {vnTime(e.at)}</Typography.Text>
                    {e.note && <div style={{ whiteSpace: 'pre-wrap' }}>{e.note}</div>}
                  </>
                ),
              }))} />
            </div>
          </Space>
        )}
      </QueryState>
      <Modal open={text !== null} title={text?.title} okText="Lưu" cancelText="Đóng" confirmLoading={act.isPending}
        onCancel={() => setText(null)}
        onOk={() => {
          setTried(true)
          if (!text || value.trim() === '') return
          act.mutate({ path: text.path, body: { [text.field]: value.trim() }, done: text.done })
        }}>
        <Typography.Paragraph>{text?.label}</Typography.Paragraph>
        {text?.hint && <Typography.Paragraph type="secondary">{text.hint}</Typography.Paragraph>}
        <Input.TextArea aria-label={text?.label} rows={4} maxLength={2000} value={value} status={blank ? 'error' : undefined}
          onChange={(e) => setValue(e.target.value)} />
        {blank && <Typography.Text type="danger">Bắt buộc nhập.</Typography.Text>}
      </Modal>
      <Modal open={assigning} title="Giao việc" okText="Giao" cancelText="Đóng" confirmLoading={act.isPending}
        okButtonProps={{ disabled: assignee === undefined }} onCancel={() => setAssigning(false)}
        onOk={() => act.mutate({ path: 'assign', body: { assigneeId: assignee }, done: 'Đã giao việc' })}>
        <Select aria-label="Người nhận việc" style={{ width: '100%' }} value={assignee} onChange={setAssignee}
          loading={assignees.isLoading} options={(assignees.data ?? []).map((a) => ({ value: a.id, label: a.email }))} />
      </Modal>
    </Drawer>
  )
}
