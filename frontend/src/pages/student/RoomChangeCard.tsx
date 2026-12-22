import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Flex, Input, List, Modal, Popconfirm, Radio, Select, Space, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../../api/client'
import { json, type RoomChangeItem, type RoomChangeKind, type RoomChangeOptions } from '../../api/types'
import { QueryState } from '../../components/ui/QueryState'
import { StatusTag } from '../../components/ui/StatusTag'
import { diffText, kindLabel, KINDS, statusLabel, statusTone } from '../../lib/roomChange'
import { vnTime } from '../../lib/tasks'
import { useApiError } from '../../lib/useApiError'

const KEY = ['me', 'room-changes']

/**
 * "Đổi phòng" in "Phòng của tôi" (spec 2026-12-22 doi-phong §5.4): ask for another bed, invite a student to swap, answer
 * invitations. {@code living}: checked in now, so a request may be sent; otherwise only the old requests show.
 */
export function RoomChangeCard({ living }: { living: boolean }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [sending, setSending] = useState(false)
  const query = useQuery({ queryKey: KEY, queryFn: () => api<RoomChangeItem[]>('/me/room-changes') })
  const options = useQuery({
    queryKey: [...KEY, 'options'],
    queryFn: () => api<RoomChangeOptions>('/me/room-changes/options'),
    enabled: living,
  })
  const act = useMutation({
    mutationFn: ({ id, path }: { id: number; path: 'accept' | 'decline' | 'cancel'; done: string }) =>
      api<RoomChangeItem>(`/me/room-changes/${id}/${path}`, json('POST')),
    onSuccess: (_, v) => message.success(v.done),
    onError,
    onSettled: () => {
      qc.invalidateQueries({ queryKey: KEY })
      qc.invalidateQueries({ queryKey: ['me', 'room'] })
    },
  })
  if (!living && !query.isError && !query.data?.length) return null

  return (
    <Card title="Đổi phòng"
      extra={living && <Button type="primary" disabled={!options.data?.canSend} onClick={() => setSending(true)}>Xin đổi phòng</Button>}>
      {living && options.data?.blockedReason && <Typography.Paragraph type="secondary">{options.data.blockedReason}</Typography.Paragraph>}
      {living && options.isError && <Typography.Paragraph type="danger">Không kiểm tra được điều kiện đổi phòng. Hãy tải lại trang.</Typography.Paragraph>}
      <QueryState query={query} errorText="Không tải được đơn đổi phòng.">
        {(data) => (
          <List size="small" dataSource={data} locale={{ emptyText: 'Bạn chưa có đơn đổi phòng nào.' }}
            renderItem={({ request: r, incoming, actions }) => (
              <List.Item key={r.id} style={{ display: 'block', paddingInline: 0 }}>
                <Flex justify="space-between" gap={8} wrap>
                  <Typography.Text strong>{r.code} · {kindLabel(r.kind)}</Typography.Text>
                  <StatusTag tone={statusTone(r.status)}>{statusLabel(r.status)}</StatusTag>
                </Flex>
                <Typography.Paragraph style={{ marginBottom: 4 }}>
                  {r.kind === 'MOVE'
                    ? `Từ ${r.bedLabel}${r.wantedRoomTypeName ? `, mong muốn ${r.wantedRoomTypeName}` : ''}`
                    : incoming
                      ? `${r.studentName} (${r.studentCode}, ${r.bedLabel}) muốn hoán đổi giường với bạn`
                      : `Hoán đổi với ${r.partnerCode}${r.partnerName ? ` — ${r.partnerName}, ${r.partnerBedLabel}` : ''}`}
                </Typography.Paragraph>
                <Typography.Paragraph type="secondary" style={{ fontSize: 13, marginBottom: 4, whiteSpace: 'pre-wrap' }}>
                  Lý do: {r.reason}
                </Typography.Paragraph>
                {r.decisionNote && <Typography.Paragraph style={{ marginBottom: 4 }}>Ghi chú: {r.decisionNote}</Typography.Paragraph>}
                <Typography.Text type="secondary" style={{ fontSize: 13 }}>
                  {vnTime(r.createdAt)}{r.status === 'INVITED' && r.respondBy ? ` · trả lời trước ${vnTime(r.respondBy)}` : ''}
                </Typography.Text>
                {actions.length > 0 && (
                  <Space wrap style={{ display: 'flex', marginTop: 8 }}>
                    {actions.includes('ACCEPT') && (
                      <Popconfirm title="Đồng ý hoán đổi giường?" okText="Đồng ý hoán đổi" cancelText="Không"
                        description={`Khi quản lý duyệt, bạn chuyển sang giường ${r.bedLabel} và ${r.studentName} chuyển sang giường ${r.partnerBedLabel} của bạn.`}
                        styles={{ root: { maxWidth: 340 } }}
                        onConfirm={() => act.mutate({ id: r.id, path: 'accept', done: 'Đã đồng ý, chờ quản lý duyệt' })}>
                        <Button type="primary" loading={act.isPending}>Đồng ý</Button>
                      </Popconfirm>
                    )}
                    {actions.includes('DECLINE') && (
                      <Popconfirm title={`Từ chối ${r.studentName}?`} okText="Từ chối lời mời" cancelText="Không"
                        onConfirm={() => act.mutate({ id: r.id, path: 'decline', done: 'Đã từ chối lời mời' })}>
                        <Button loading={act.isPending}>Từ chối</Button>
                      </Popconfirm>
                    )}
                    {actions.includes('CANCEL') && (
                      <Popconfirm title={`Hủy đơn ${r.code}?`} description="Đơn đã hủy không mở lại được." okText="Đồng ý hủy" cancelText="Không"
                        onConfirm={() => act.mutate({ id: r.id, path: 'cancel', done: 'Đã hủy đơn' })}>
                        <Button danger loading={act.isPending}>Hủy đơn</Button>
                      </Popconfirm>
                    )}
                  </Space>
                )}
              </List.Item>
            )} />
        )}
      </QueryState>
      {sending && options.data && <SendModal options={options.data} onClose={() => setSending(false)} />}
    </Card>
  )
}

function SendModal({ options, onClose }: { options: RoomChangeOptions; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [kind, setKind] = useState<RoomChangeKind>('MOVE')
  const [wanted, setWanted] = useState<number>()
  const [partner, setPartner] = useState('')
  const [reason, setReason] = useState('')
  const [tried, setTried] = useState(false)
  const send = useMutation({
    mutationFn: () => api<RoomChangeItem>('/me/room-changes', json('POST', kind === 'MOVE'
      ? { kind, reason: reason.trim(), wantedRoomTypeId: wanted }
      : { kind, reason: reason.trim(), partnerStudentCode: partner.trim() })),
    onSuccess: (r) => {
      message.success(r.request.kind === 'SWAP' ? 'Đã gửi lời mời hoán đổi' : `Đã gửi đơn ${r.request.code}`)
      onClose()
    },
    onError,
    onSettled: () => qc.invalidateQueries({ queryKey: KEY }),
  })
  const noPartner = kind === 'SWAP' && partner.trim() === ''
  const noReason = reason.trim() === ''
  return (
    <Modal open title="Xin đổi phòng" okText="Gửi đơn" cancelText="Đóng" confirmLoading={send.isPending} onCancel={onClose}
      onOk={() => {
        setTried(true)
        if (!noPartner && !noReason) send.mutate()
      }}>
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Radio.Group value={kind} onChange={(e) => setKind(e.target.value)} options={KINDS.map((k) => ({ value: k, label: kindLabel(k) }))} />
        {kind === 'MOVE' ? (
          <>
            <Select allowClear aria-label="Loại phòng mong muốn" placeholder="Loại phòng mong muốn (không bắt buộc)" style={{ width: '100%' }}
              value={wanted} onChange={setWanted}
              options={options.roomTypes.map((t) => ({
                value: t.roomTypeId, label: `${t.name} — ${t.price === null ? 'chưa có giá kỳ này' : diffText(t.diff)}`,
              }))} />
            <Typography.Text type="secondary">
              Tiền chênh ước tính đến hôm nay. Nếu phải trả thêm, bạn nhận hóa đơn hạn 7 ngày khi đơn được duyệt. Không chọn loại
              thì quản lý chỉ xếp phòng không đắt hơn phòng hiện tại.
            </Typography.Text>
          </>
        ) : (
          <>
            <Input aria-label="MSSV của bạn muốn hoán đổi" placeholder="MSSV của bạn muốn hoán đổi" maxLength={20} value={partner}
              onChange={(e) => setPartner(e.target.value)} status={tried && noPartner ? 'error' : undefined} />
            {tried && noPartner && <Typography.Text type="danger">Nhập MSSV của bạn muốn hoán đổi.</Typography.Text>}
            <Typography.Text type="secondary">
              Hai phòng phải cùng giá. Bạn kia thấy tên, giường và lý do của bạn, và phải đồng ý trước khi quản lý duyệt.
            </Typography.Text>
          </>
        )}
        <Input.TextArea aria-label="Lý do" placeholder="Lý do xin đổi phòng" rows={3} maxLength={500} value={reason}
          onChange={(e) => setReason(e.target.value)} status={tried && noReason ? 'error' : undefined} />
        {tried && noReason && <Typography.Text type="danger">Nhập lý do.</Typography.Text>}
      </Space>
    </Modal>
  )
}
