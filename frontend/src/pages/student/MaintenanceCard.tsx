import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Checkbox, Flex, Input, List, Modal, Popconfirm, Radio, Select, Space, Timeline, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../../api/client'
import { json, type MaintenanceCategory, type MaintenanceDetail, type MaintenanceRequest, type MaintenanceUrgency, type MyAsset } from '../../api/types'
import { PhotoThumbs } from '../../components/PhotoThumbs'
import { QueryState } from '../../components/ui/QueryState'
import { StatusTag } from '../../components/ui/StatusTag'
import { CATEGORIES, categoryLabel, eventLabel, statusLabel, statusTone, urgencyLabel, URGENCIES } from '../../lib/maintenance'
import { vnTime } from '../../lib/tasks'
import { useApiError } from '../../lib/useApiError'

const OPEN = ['OPEN', 'IN_PROGRESS', 'RESOLVED']

/**
 * "Sửa chữa" in "Phòng của tôi" (spec 2026-12-22 §5): the room's tickets, a report form without photos (only the app
 * takes photos), and confirm / not fixed. {@code living}: the student lives in a room now and may report.
 */
export function MaintenanceCard({ living }: { living: boolean }) {
  const query = useQuery({ queryKey: ['me', 'maintenance'], queryFn: () => api<MaintenanceRequest[]>('/me/maintenance-requests') })
  const [reporting, setReporting] = useState(false)
  const [open, setOpen] = useState<number | null>(null)
  if (!living && query.data?.length === 0) return null
  return (
    <Card title="Sửa chữa" extra={living && <Button type="primary" onClick={() => setReporting(true)}>Báo hư hỏng</Button>}>
      <QueryState query={query} errorText="Không tải được phiếu sửa chữa.">
        {(data) => (
          <List size="small" dataSource={data} locale={{ emptyText: 'Phòng chưa có phiếu sửa chữa nào.' }}
            renderItem={(r) => (
              <List.Item key={r.id} style={{ display: 'block', paddingInline: 0, cursor: 'pointer' }} data-testid={`ticket-${r.id}`}
                onClick={() => setOpen(r.id)}>
                <Flex justify="space-between" gap={8} wrap>
                  <Typography.Text strong>{r.code} · {categoryLabel(r.category)}</Typography.Text>
                  <StatusTag tone={statusTone(r.status)}>{statusLabel(r.status)}</StatusTag>
                </Flex>
                <Typography.Text type="secondary" style={{ fontSize: 13 }}>{vnTime(r.createdAt)} · {r.reporterName}</Typography.Text>
              </List.Item>
            )} />
        )}
      </QueryState>
      {reporting && <ReportModal openTickets={(query.data ?? []).filter((r) => OPEN.includes(r.status))} onClose={() => setReporting(false)} />}
      {open !== null && <TicketModal id={open} onClose={() => setOpen(null)} />}
    </Card>
  )
}

function ReportModal({ openTickets, onClose }: { openTickets: MaintenanceRequest[]; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [category, setCategory] = useState<MaintenanceCategory>()
  const [urgency, setUrgency] = useState<MaintenanceUrgency>('NORMAL')
  const [description, setDescription] = useState('')
  const [staffMayEnter, setStaffMayEnter] = useState(false)
  const [assetId, setAssetId] = useState<number>()
  const [tried, setTried] = useState(false)
  // Optional: without the list the report still goes out.
  const assets = useQuery({ queryKey: ['me', 'assets'], queryFn: () => api<MyAsset[]>('/me/assets'), retry: false })
  const send = useMutation({
    mutationFn: () => api<MaintenanceDetail>('/me/maintenance-requests',
      json('POST', { category, description: description.trim(), urgency, staffMayEnter, photoIds: [], assetId })),
    onSuccess: (d) => {
      message.success(`Đã gửi phiếu ${d.request.code}`)
      qc.invalidateQueries({ queryKey: ['me', 'maintenance'] })
      onClose()
    },
    onError,
  })
  const missing = !category || description.trim() === ''
  return (
    <Modal open title="Báo hư hỏng" okText="Gửi phiếu" cancelText="Đóng" confirmLoading={send.isPending} onCancel={onClose}
      onOk={() => {
        setTried(true)
        if (!missing) send.mutate()
      }}>
      <Space orientation="vertical" style={{ width: '100%' }}>
        {openTickets.length > 0 && (
          <Alert type="info" showIcon title="Phòng đang có phiếu chưa đóng"
            description={openTickets.map((r) => `${r.code} · ${categoryLabel(r.category)} · ${statusLabel(r.status)}`).join('; ')} />
        )}
        <Typography.Text>Loại hư hỏng</Typography.Text>
        <Radio.Group value={category} onChange={(e) => setCategory(e.target.value)}
          options={CATEGORIES.map((c) => ({ value: c, label: categoryLabel(c) }))} />
        {tried && !category && <Typography.Text type="danger">Chọn loại hư hỏng.</Typography.Text>}
        {!!assets.data?.length && (
          <>
            <Typography.Text>Món bị hỏng (không bắt buộc)</Typography.Text>
            <Select aria-label="Món bị hỏng" allowClear placeholder="Chọn món" style={{ width: '100%' }} value={assetId}
              onChange={(id: number | undefined) => {
                setAssetId(id)
                const asset = assets.data.find((a) => a.id === id)
                if (asset) setCategory(asset.requestCategory)
              }}
              options={assets.data.map((a) => ({ value: a.id, label: a.scope === 'SHARED' ? `${a.name} (đồ chung)` : a.name }))} />
          </>
        )}
        <Typography.Text>Mức độ</Typography.Text>
        <Radio.Group value={urgency} onChange={(e) => setUrgency(e.target.value)}
          options={URGENCIES.map((u) => ({ value: u, label: urgencyLabel(u) }))} />
        <Input.TextArea aria-label="Mô tả hư hỏng" placeholder="Mô tả hư hỏng: ở đâu, từ khi nào, có nguy hiểm không" rows={4}
          maxLength={2000} value={description} onChange={(e) => setDescription(e.target.value)}
          status={tried && description.trim() === '' ? 'error' : undefined} />
        {tried && description.trim() === '' && <Typography.Text type="danger">Nhập mô tả hư hỏng.</Typography.Text>}
        <Checkbox checked={staffMayEnter} onChange={(e) => setStaffMayEnter(e.target.checked)}>
          Cho phép cán bộ vào phòng sửa khi mình vắng mặt
        </Checkbox>
        <Typography.Text type="secondary">Muốn gửi kèm ảnh, hãy báo qua ứng dụng CampusStay trên điện thoại.</Typography.Text>
      </Space>
    </Modal>
  )
}

function TicketModal({ id, onClose }: { id: number; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [reopening, setReopening] = useState(false)
  const [reason, setReason] = useState('')
  const [tried, setTried] = useState(false)
  const detail = useQuery({ queryKey: ['me', 'maintenance', id], queryFn: () => api<MaintenanceDetail>(`/me/maintenance-requests/${id}`) })
  const act = useMutation({
    mutationFn: ({ path, body }: { path: string; body?: unknown; done: string }) =>
      api<MaintenanceDetail>(`/me/maintenance-requests/${id}/${path}`, json('POST', body)),
    onSuccess: (_, v) => {
      message.success(v.done)
      setReopening(false)
    },
    onError,
    onSettled: () => qc.invalidateQueries({ queryKey: ['me', 'maintenance'] }),
  })
  const actions = detail.data?.actions ?? []
  return (
    <Modal open title={detail.data?.request.code ?? 'Phiếu sửa chữa'} onCancel={onClose} footer={null}>
      <QueryState query={detail} errorText="Không tải được phiếu sửa chữa.">
        {(d) => (
          <Space orientation="vertical" style={{ width: '100%' }}>
            <StatusTag tone={statusTone(d.request.status)}>{statusLabel(d.request.status)}</StatusTag>
            <Typography.Text>{categoryLabel(d.request.category)} · {urgencyLabel(d.request.urgency)} · {d.request.roomLabel}</Typography.Text>
            {d.request.assetId && <Typography.Text>Món bị hỏng: {d.request.assetName} · {d.request.assetCode}</Typography.Text>}
            <Typography.Paragraph style={{ whiteSpace: 'pre-wrap' }}>{d.request.description}</Typography.Paragraph>
            {d.photoIds.length > 0 && <PhotoThumbs ids={d.photoIds} />}
            {d.request.confirmBy && d.request.status === 'RESOLVED' && (
              <Typography.Text>Hãy xác nhận trước {vnTime(d.request.confirmBy)}; quá hạn phiếu tự đóng.</Typography.Text>
            )}
            <Timeline items={d.events.map((e) => ({
              children: <>{eventLabel(e.kind)} <Typography.Text type="secondary">— {e.actorLabel}, {vnTime(e.at)}</Typography.Text>
                {e.note && <div style={{ whiteSpace: 'pre-wrap' }}>{e.note}</div>}</>,
            }))} />
            <Space wrap>
              {actions.includes('CONFIRM') && (
                <Button type="primary" loading={act.isPending} onClick={() => act.mutate({ path: 'confirm', done: 'Cảm ơn bạn đã xác nhận' })}>
                  Đã sửa xong
                </Button>
              )}
              {actions.includes('REOPEN') && <Button onClick={() => { setReason(''); setTried(false); setReopening(true) }}>Chưa sửa xong</Button>}
              {actions.includes('CANCEL') && (
                <Popconfirm title={`Hủy phiếu ${d.request.code}?`} description="Phiếu đã hủy không mở lại được." okText="Đồng ý hủy"
                  cancelText="Không" onConfirm={() => act.mutate({ path: 'cancel', done: 'Đã hủy phiếu' })}>
                  <Button danger loading={act.isPending}>Hủy phiếu</Button>
                </Popconfirm>
              )}
            </Space>
            {reopening && (
              <Space orientation="vertical" style={{ width: '100%' }}>
                <Input.TextArea aria-label="Điều chưa ổn" placeholder="Điều gì chưa ổn?" rows={3} maxLength={2000} value={reason}
                  onChange={(e) => setReason(e.target.value)} status={tried && reason.trim() === '' ? 'error' : undefined} />
                {tried && reason.trim() === '' && <Typography.Text type="danger">Nhập điều chưa ổn.</Typography.Text>}
                <Button type="primary" loading={act.isPending} onClick={() => {
                  setTried(true)
                  if (reason.trim() !== '') act.mutate({ path: 'reopen', body: { reason: reason.trim() }, done: 'Đã báo cán bộ sửa lại' })
                }}>Gửi</Button>
              </Space>
            )}
          </Space>
        )}
      </QueryState>
    </Modal>
  )
}
