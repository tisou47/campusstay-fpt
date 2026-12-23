import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Checkbox, Descriptions, Drawer, Input, Modal, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type InspectionRecord, type RoomChangeDetail, type RoomChangeRequest } from '../api/types'
import { kindLabel, statusLabel, statusTone } from '../lib/roomChange'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { BedPicker } from './BedPicker'
import { InspectionForm, emptyInspection, recordBody, type InspectionValue } from './InspectionForm'
import { QueryState } from './ui/QueryState'
import { StatusTag } from './ui/StatusTag'

/** One room-change request for the manager: approve (a move picks the bed) or reject with a reason (spec 2026-12-22 doi-phong §5.4). */
export function RoomChangeDrawer({ id, onClose }: { id: number | null; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [dialog, setDialog] = useState<'approve' | 'reject' | null>(null)
  const [bed, setBed] = useState<number | null>(null)
  const [oldRoom, setOldRoom] = useState<InspectionValue>(emptyInspection)
  const [withRecord, setWithRecord] = useState(false)
  const [record, setRecord] = useState<InspectionValue>(emptyInspection)
  const [note, setNote] = useState('')
  const [tried, setTried] = useState(false)

  const detail = useQuery({
    queryKey: ['room-changes', 'detail', id],
    queryFn: () => api<RoomChangeDetail>(`/admin/room-changes/${id}`),
    enabled: id !== null,
  })
  const act = useMutation({
    mutationFn: ({ path, body }: { path: 'approve' | 'reject'; body: unknown; done: string }) =>
      api<RoomChangeDetail>(`/admin/room-changes/${id}/${path}`, json('POST', body)),
    onSuccess: (_, v) => {
      message.success(v.done)
      setDialog(null)
      qc.invalidateQueries({ queryKey: ['stays'] })
      qc.invalidateQueries({ queryKey: ['payments'] })
    },
    onError,
    // A refused action too: the request or the free beds changed under us.
    onSettled: () => qc.invalidateQueries({ queryKey: ['room-changes'] }),
  })
  const openDialog = (d: 'approve' | 'reject') => {
    setBed(null)
    setOldRoom(emptyInspection)
    setWithRecord(false)
    setRecord(emptyInspection)
    setNote('')
    setTried(false)
    setDialog(d)
  }
  const request = detail.data?.request
  const pending = request?.status === 'PENDING' // the student may cancel while a dialog is open
  const isMove = request?.kind === 'MOVE'
  const targets = detail.data?.targets
  const free = targets?.some((t) => t.bedSpaceId === bed) ?? false // a reload may have dropped the chosen bed
  const oldBooking = detail.data?.bookingId
  const { data: records } = useQuery({
    queryKey: ['stays', 'records', oldBooking],
    queryFn: () => api<InspectionRecord[]>(`/admin/bookings/${oldBooking}/inspections`),
    enabled: pending && isMove && dialog === 'approve',
  })
  const uploading = [...oldRoom.photos, ...(withRecord ? record.photos : [])].some((p) => p.status === 'uploading')
  const oldRoomBlank = Object.keys(oldRoom.conditions).length === 0
  const blank = tried && note.trim() === ''

  return (
    <Drawer open={id !== null} onClose={onClose} size="large" destroyOnHidden
      title={request ? `${request.code} — ${request.studentCode}` : 'Đơn đổi phòng'}>
      <QueryState query={detail} errorText="Không tải được đơn đổi phòng.">
        {({ request: r }) => (
          <Space orientation="vertical" size="large" style={{ width: '100%' }}>
            {r.status === 'PENDING' && (
              <Space wrap>
                <Button type="primary" onClick={() => openDialog('approve')}>Duyệt</Button>
                <Button danger onClick={() => openDialog('reject')}>Từ chối</Button>
              </Space>
            )}
            <Facts r={r} />
          </Space>
        )}
      </QueryState>
      <Modal open={pending && dialog === 'approve'} title={isMove ? 'Duyệt chuyển phòng' : 'Duyệt hoán đổi giường'} cancelText="Đóng"
        okText={isMove ? 'Duyệt và chuyển' : 'Duyệt và hoán đổi'} confirmLoading={act.isPending} width={isMove ? 900 : 640}
        okButtonProps={{ disabled: isMove && (!free || oldRoomBlank || uploading) }} onCancel={() => setDialog(null)} destroyOnHidden
        onOk={() => act.mutate({
          path: 'approve', done: 'Đã duyệt đơn và đổi giường',
          body: isMove ? { bedSpaceId: bed, oldRoom: recordBody(oldRoom), inspection: withRecord ? recordBody(record) : undefined } : {},
        })}>
        {isMove ? (
          <Space orientation="vertical" style={{ width: '100%' }}>
            <Typography.Text>
              {request.studentName} đang ở {request.bedLabel}. Danh sách chỉ có giường không đắt hơn{' '}
              {request.wantedRoomTypeName ? `loại đã xin (${request.wantedRoomTypeName})` : 'phòng hiện tại'}.
            </Typography.Text>
            {targets?.length === 0 && <Alert type="warning" showIcon title="Không còn giường trống phù hợp" />}
            <BedPicker targets={targets} loading={detail.isFetching} value={free ? bed : null}
              onChange={(b) => { setBed(b); setRecord(emptyInspection) }} />
            <Typography.Title level={5} style={{ margin: 0 }}>Phòng cũ ({request.bedLabel})</Typography.Title>
            <Typography.Text type="secondary">
              Kiểm phòng cũ trước khi duyệt. Món Tốt lúc nhận phòng mà nay hỏng hoặc mất sẽ ra hóa đơn bồi thường; món dùng
              chung chia đều cho những người đang ở phòng này.
            </Typography.Text>
            <InspectionForm bookingId={detail.data!.bookingId} value={oldRoom} onChange={setOldRoom}
              baseline={records?.find((r) => r.kind === 'CHECK_IN')?.items ?? []} />
            <Typography.Title level={5} style={{ margin: 0 }}>Phòng mới</Typography.Title>
            <Checkbox checked={withRecord} onChange={(e) => setWithRecord(e.target.checked)}>
              Lập biên bản nhận phòng ở phòng mới (không lập thì sinh viên tự khai)
            </Checkbox>
            {withRecord && (free && bed ? (
              <InspectionForm bookingId={detail.data!.bookingId} bedSpaceId={bed} value={record} onChange={setRecord} />
            ) : <Typography.Text type="secondary">Chọn giường mới để hiện các món cần kiểm.</Typography.Text>)}
          </Space>
        ) : request && (
          <Typography.Text>
            {request.studentName} chuyển sang {request.partnerBedLabel}, {request.partnerName} chuyển sang {request.bedLabel}.
            Hai phòng cùng giá nên không phát sinh tiền. Không hoàn tác được.
          </Typography.Text>
        )}
      </Modal>
      <Modal open={pending && dialog === 'reject'} title="Từ chối đơn" okText="Gửi từ chối" cancelText="Đóng" okButtonProps={{ danger: true }}
        confirmLoading={act.isPending} onCancel={() => setDialog(null)}
        onOk={() => {
          setTried(true)
          if (note.trim() !== '') act.mutate({ path: 'reject', body: { note: note.trim() }, done: 'Đã từ chối đơn' })
        }}>
        <Typography.Paragraph type="secondary">Sinh viên đọc được lý do này.</Typography.Paragraph>
        <Input.TextArea aria-label="Lý do từ chối" rows={4} maxLength={500} value={note} status={blank ? 'error' : undefined}
          onChange={(e) => setNote(e.target.value)} />
        {blank && <Typography.Text type="danger">Bắt buộc nhập.</Typography.Text>}
      </Modal>
    </Drawer>
  )
}

function Facts({ r }: { r: RoomChangeRequest }) {
  return (
    <Descriptions column={1} size="small" bordered>
      <Descriptions.Item label="Trạng thái"><StatusTag tone={statusTone(r.status)}>{statusLabel(r.status)}</StatusTag></Descriptions.Item>
      <Descriptions.Item label="Loại đơn">{kindLabel(r.kind)}</Descriptions.Item>
      <Descriptions.Item label="Sinh viên">{r.studentCode} — {r.studentName}</Descriptions.Item>
      <Descriptions.Item label="Giường lúc gửi">{r.bedLabel} ({r.roomTypeName})</Descriptions.Item>
      {r.kind === 'MOVE'
        ? <Descriptions.Item label="Loại phòng mong muốn">{r.wantedRoomTypeName ?? 'Không ghi'}</Descriptions.Item>
        : <Descriptions.Item label="Hoán đổi với">{r.partnerCode} — {r.partnerName}, {r.partnerBedLabel}</Descriptions.Item>}
      <Descriptions.Item label="Lý do"><span style={{ whiteSpace: 'pre-wrap' }}>{r.reason}</span></Descriptions.Item>
      <Descriptions.Item label="Gửi lúc">{vnTime(r.createdAt)}</Descriptions.Item>
      {r.status === 'INVITED' && r.respondBy && <Descriptions.Item label="Hạn trả lời lời mời">{vnTime(r.respondBy)}</Descriptions.Item>}
      {r.decidedAt && <Descriptions.Item label="Quyết định lúc">{vnTime(r.decidedAt)}</Descriptions.Item>}
      {r.decisionNote && <Descriptions.Item label="Ghi chú">{r.decisionNote}</Descriptions.Item>}
    </Descriptions>
  )
}
