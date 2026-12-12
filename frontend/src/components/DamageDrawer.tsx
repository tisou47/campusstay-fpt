import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Descriptions, Drawer, Input, InputNumber, Radio, Space, Table, Tag, Tooltip, Typography } from 'antd'
import { useEffect, useState } from 'react'
import { api, blobUrl } from '../api/client'
import {
  json, type ChargeShare, type ChargeStatus, type DamageCharge, type DecisionAction, type DisputeDetail,
  type InspectionRecord, type PhotoMeta, type Settlement,
} from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { formatVnd, moneyInput } from '../lib/format'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { PhotoThumbs } from './PhotoThumbs'
import { SettlementTable, bookingLabel } from './StayModals'
import { SyncedCompare } from './SyncedCompare'

const STATUS: Record<ChargeStatus, { label: string; color?: string }> = {
  PENDING: { label: 'Chờ xác nhận' },
  DISPUTED: { label: 'Đang khiếu nại', color: 'orange' },
  DECIDED: { label: 'Đã quyết định', color: 'blue' },
  ISSUED: { label: 'Đã phát hành', color: 'green' },
  WAIVED: { label: 'Đã miễn', color: 'default' },
}

/** A photo fetched with the auth header, as an object URL (null while loading or when there is none). */
function usePhoto(id: string | undefined) {
  const [url, setUrl] = useState<string | null>(null)
  useEffect(() => {
    if (!id) return
    let alive = true
    let made: string | null = null
    blobUrl(`/files/${id}`).then((u) => {
      made = u
      if (alive) setUrl(u)
    }).catch(() => undefined)
    return () => {
      alive = false
      if (made) URL.revokeObjectURL(made)
    }
  }, [id])
  return id ? url : null
}

/** "a1b2c3d4 · 11/12/2026 10:00", the full hash on hover. */
function Hashes({ ids, photos }: { ids: string[]; photos: Record<string, PhotoMeta> }) {
  if (!ids.length) return null
  return (
    <Space orientation="vertical" size={0}>
      {ids.map((id) => {
        const m = photos[id]
        return (
          <Typography.Text key={id} type="secondary" style={{ fontSize: 12 }}>
            {m?.sha256 ? <Tooltip title={m.sha256}><code>{m.sha256.slice(0, 8)}</code></Tooltip> : 'ảnh cũ (không băm)'}
            {m?.capturedAt && <> · chụp {vnTime(m.capturedAt)}</>}
          </Typography.Text>
        )
      })}
    </Space>
  )
}

function itemNote(record: InspectionRecord | null, code: string) {
  return record?.items.find((i) => i.code === code)?.note ?? null
}

/** One item: the check-in and check-out photos compared, notes, hashes. */
function ItemEvidence({ charge, detail }: { charge: DamageCharge; detail: DisputeDetail }) {
  const { checkIn, checkOut, review } = detail.review
  const inIds = checkIn?.itemPhotos?.[charge.itemCode] ?? []
  const outIds = checkOut?.itemPhotos?.[charge.itemCode] ?? []
  const left = usePhoto(inIds[0])
  const right = usePhoto(outIds[0])
  const staffNote = review?.items.find((i) => i.code === charge.itemCode)?.note
  return (
    <>
      <SyncedCompare left={{ url: left, caption: 'Ảnh nhận phòng' }} right={{ url: right, caption: 'Ảnh trả phòng' }} />
      <Descriptions size="small" column={1} style={{ marginTop: 8 }}>
        <Descriptions.Item label="Ghi chú nhận phòng">{itemNote(checkIn, charge.itemCode) ?? '—'}</Descriptions.Item>
        <Descriptions.Item label="Ghi chú trả phòng (sinh viên)">{itemNote(checkOut, charge.itemCode) ?? '—'}</Descriptions.Item>
        <Descriptions.Item label="Ghi chú nhân viên">{staffNote ?? review?.damageReason ?? '—'}</Descriptions.Item>
        <Descriptions.Item label="Mã băm, giờ chụp">
          <Space orientation="vertical" size={0}>
            <Hashes ids={inIds} photos={detail.photos} />
            <Hashes ids={outIds} photos={detail.photos} />
          </Space>
        </Descriptions.Item>
      </Descriptions>
    </>
  )
}

type Decision = { action: DecisionAction; amount: number | null; reason: string }

const NO_DECISION: Decision = { action: 'KEEP', amount: null, reason: '' }

/**
 * Slice 14 spec 3.5, 4.2, 4.3: a check-out's damage charges for the manager. Evidence per item (photos compared,
 * notes, hashes), the split, the disputes; with a dispute open, a decision per charge that settles at once; before
 * any dispute, the split can be changed.
 */
export function DamageDrawer({ bookingId, onClose }: { bookingId: number | null; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message, modal } = App.useApp()
  const manager = useHasRole('DORM_MANAGER')
  const [decisions, setDecisions] = useState<Record<number, Decision>>({})
  // Slice 14 plan ruling 11: the overstay amount is decided like a charge; untouched = kept.
  const [overstay, setOverstay] = useState<Decision | null>(null)
  const [editing, setEditing] = useState<DamageCharge | null>(null)
  const [amounts, setAmounts] = useState<Record<number, number | null>>({})
  const [splitReason, setSplitReason] = useState('')
  const { data, isLoading } = useQuery({
    queryKey: ['dispute', bookingId],
    queryFn: () => api<DisputeDetail>(`/admin/bookings/${bookingId}/dispute`),
    enabled: bookingId !== null,
  })
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['dispute', bookingId] })
    qc.invalidateQueries({ queryKey: ['checkout-review', bookingId] })
    qc.invalidateQueries({ queryKey: ['tasks'] })
  }
  const decide = useMutation({
    mutationFn: () => api<Settlement>(`/admin/bookings/${bookingId}/dispute/decision`, json('POST', {
      charges: Object.entries(decisions).map(([chargeId, d]) => ({ chargeId: Number(chargeId), ...d })),
      overstay: overstay ?? undefined,
    })),
    onSuccess: () => {
      message.success('Đã quyết định khiếu nại và quyết toán')
      refresh()
    },
    onError,
  })
  const split = useMutation({
    mutationFn: (c: DamageCharge) => api<DamageCharge>(`/admin/bookings/${bookingId}/damage-charges/${c.id}/shares`, json('PUT', {
      shares: c.shares.map((s) => ({ bookingId: s.bookingId, amount: amounts[s.bookingId] ?? 0 })),
      reason: splitReason,
    })),
    onSuccess: () => {
      message.success('Đã sửa cách chia và gửi lại bảng kê; hạn đồng ý tính lại từ đầu')
      setEditing(null)
      refresh()
    },
    onError,
  })
  const close = () => {
    setDecisions({})
    setOverstay(null)
    setEditing(null)
    onClose()
  }

  const inReview = data?.review.booking.status === 'CHECKOUT_REVIEW'
  const disputed = data?.charges.filter((c) => c.status === 'DISPUTED') ?? []
  const deciding = manager && inReview && data!.disputes.length > 0
  const decisionsReady = disputed.every((c) => {
    const d = decisions[c.id]
    return d && d.reason.trim() && (d.action !== 'REDUCE' || d.amount !== null)
  }) && (!overstay || (overstay.reason.trim() !== '' && (overstay.action !== 'REDUCE' || overstay.amount !== null)))
  const overstayAmount = Number(data?.review.review?.statement.overstayAmount ?? 0)
  const setDecision = (id: number, patch: Partial<Decision>) =>
    setDecisions((all) => ({ ...all, [id]: { ...NO_DECISION, ...all[id], ...patch } }))
  const startEdit = (c: DamageCharge) => {
    setEditing(c)
    setSplitReason('')
    setAmounts(Object.fromEntries(c.shares.map((s) => [s.bookingId, s.amount])))
  }
  const editSum = editing ? editing.shares.reduce((t, s) => t + Number(amounts[s.bookingId] ?? 0), 0) : 0

  const overview = (r: InspectionRecord | null) => {
    if (!r) return []
    const item = new Set(Object.values(r.itemPhotos ?? {}).flat())
    return r.photoIds.filter((id) => !item.has(id))
  }

  return (
    <Drawer title="Bồi thường và khiếu nại" open={bookingId !== null} size="min(1280px, 100vw)" onClose={close}
      loading={isLoading} destroyOnHidden>
      {data && (
        <>
          <Typography.Paragraph strong>{bookingLabel(data.review.booking)}</Typography.Paragraph>
          {data.disputes.length > 0 && (
            <Alert type="warning" showIcon style={{ marginBottom: 16 }} title="Khiếu nại" description={
              <Space orientation="vertical">
                {data.disputes.map((d) => (
                  <span key={d.bookingId}><b>{d.studentCode} — {d.fullName}</b> ({vnTime(d.createdAt)}): {d.reason}</span>
                ))}
              </Space>
            } />
          )}
          {data.review.review?.damageAmount != null && (
            <Alert type="info" showIcon style={{ marginBottom: 16 }} title={
              `Nhân viên đã sửa tay tiền hư hỏng của người trả phòng thành ${formatVnd(data.review.review.damageAmount)}`
              + (data.review.review.damageReason ? ` (lý do: ${data.review.review.damageReason})` : '')
            } description="Số này giữ nguyên khi giữ khoản hoặc chỉ đổi phần của bạn cùng phòng; sẽ bị bỏ nếu quyết định làm đổi phần của người trả phòng." />
          )}
          {data.charges.length === 0 &&<Alert type="info" showIcon title="Lượt trả phòng này không có khoản bồi thường." />}
          {data.charges.map((c) => (
            <Card key={c.id} size="small" style={{ marginBottom: 16 }} title={
              <Space>
                {c.itemName}
                <Tag>{c.scope === 'SHARED' ? 'Dùng chung' : 'Cá nhân'}</Tag>
                {formatVnd(c.total)}
                <Tag color={STATUS[c.status].color}>{STATUS[c.status].label}</Tag>
              </Space>
            } extra={manager && inReview && c.status === 'PENDING' && editing?.id !== c.id
              && <Button size="small" onClick={() => startEdit(c)}>Sửa cách chia</Button>}>
              <ItemEvidence charge={c} detail={data} />
              <Table<ChargeShare> rowKey="bookingId" size="small" pagination={false} dataSource={c.shares} style={{ marginTop: 8 }}
                columns={[
                  { title: 'Sinh viên', key: 's', render: (_: unknown, s) => <>{s.studentCode} — {s.fullName}{s.leaver && <Tag style={{ marginLeft: 8 }}>Người trả phòng</Tag>}</> },
                  {
                    title: 'Phần chia',
                    key: 'amount',
                    render: (_: unknown, s) => editing?.id === c.id
                      ? <InputNumber<number> min={0} style={{ width: 160 }} {...moneyInput} value={amounts[s.bookingId]}
                          onChange={(v) => setAmounts((a) => ({ ...a, [s.bookingId]: v }))} />
                      : formatVnd(s.amount),
                  },
                  { title: 'Hóa đơn', dataIndex: 'invoiceId', render: (id: number | null) => (id ? `#${id}` : '—') },
                ]} />
              {c.decisionReason && <Typography.Paragraph style={{ marginTop: 8 }}>Lý do quyết định: {c.decisionReason}</Typography.Paragraph>}
              {editing?.id === c.id && (
                <Space wrap style={{ marginTop: 8 }}>
                  <Typography.Text type={editSum > c.total ? 'danger' : undefined}>Tổng {formatVnd(editSum)} / {formatVnd(c.total)}</Typography.Text>
                  <Input style={{ width: 320 }} maxLength={500} placeholder="Lý do (bắt buộc)" value={splitReason}
                    onChange={(e) => setSplitReason(e.target.value)} />
                  <Button type="primary" disabled={!splitReason.trim() || editSum > c.total} loading={split.isPending}
                    onClick={() => split.mutate(c)}>Lưu và gửi lại bảng kê</Button>
                  <Button onClick={() => setEditing(null)}>Hủy</Button>
                </Space>
              )}
              {deciding && c.status === 'DISPUTED' && (
                <Space wrap style={{ marginTop: 8 }}>
                  <Radio.Group value={decisions[c.id]?.action ?? 'KEEP'} onChange={(e) => setDecision(c.id, { action: e.target.value })}
                    options={[{ value: 'KEEP', label: 'Giữ' }, { value: 'REDUCE', label: 'Giảm' }, { value: 'WAIVE', label: 'Miễn' }]} />
                  {decisions[c.id]?.action === 'REDUCE' && (
                    <InputNumber<number> min={0} style={{ width: 180 }} {...moneyInput} placeholder="Số tiền mới"
                      value={decisions[c.id]?.amount} onChange={(v) => setDecision(c.id, { amount: v })} />
                  )}
                  <Input style={{ width: 320 }} maxLength={500} placeholder="Lý do (bắt buộc)" value={decisions[c.id]?.reason}
                    onChange={(e) => setDecision(c.id, { reason: e.target.value })} />
                </Space>
              )}
            </Card>
          ))}
          <Space align="start" size={32} wrap>
            <div>
              <Typography.Text strong>Ảnh toàn cảnh nhận phòng</Typography.Text>
              <PhotoThumbs ids={overview(data.review.checkIn)} />
              <Hashes ids={overview(data.review.checkIn)} photos={data.photos} />
            </div>
            <div>
              <Typography.Text strong>Ảnh toàn cảnh trả phòng</Typography.Text>
              <PhotoThumbs ids={overview(data.review.checkOut)} />
              <Hashes ids={overview(data.review.checkOut)} photos={data.photos} />
            </div>
            {!!data.review.review?.photoIds.length && (
              <div>
                <Typography.Text strong>Ảnh nhân viên chụp lúc kiểm tra</Typography.Text>
                <PhotoThumbs ids={data.review.review.photoIds} />
                <Hashes ids={data.review.review.photoIds} photos={data.photos} />
              </div>
            )}
          </Space>
          {data.review.review && <SettlementTable s={data.review.review.statement} statement />}
          {deciding && overstayAmount > 0 && (
            <Card size="small" style={{ marginTop: 12 }} title={`Tiền ở quá hạn: ${formatVnd(overstayAmount)}`}>
              <Space wrap>
                <Radio.Group value={overstay?.action ?? 'KEEP'}
                  onChange={(e) => setOverstay({ ...NO_DECISION, ...overstay, action: e.target.value })}
                  options={[{ value: 'KEEP', label: 'Giữ' }, { value: 'REDUCE', label: 'Giảm' }, { value: 'WAIVE', label: 'Miễn' }]} />
                {overstay?.action === 'REDUCE' && (
                  <InputNumber<number> min={0} style={{ width: 180 }} {...moneyInput} placeholder="Số tiền mới"
                    value={overstay.amount} onChange={(v) => setOverstay({ ...overstay, amount: v })} />
                )}
                <Input style={{ width: 320 }} maxLength={500} placeholder="Lý do (bắt buộc khi đổi)" value={overstay?.reason}
                  onChange={(e) => setOverstay({ ...NO_DECISION, ...overstay, reason: e.target.value })} />
              </Space>
            </Card>
          )}
          {deciding && (
            <Button type="primary" danger style={{ marginTop: 16 }} disabled={!decisionsReady} loading={decide.isPending}
              onClick={() => modal.confirm({
                title: 'Quyết định và quyết toán?',
                content: 'Quyết định là cuối cùng. Lượt trả phòng được quyết toán ngay và mọi người có phần nhận thông báo kết quả.',
                okText: 'Quyết định',
                cancelText: 'Hủy',
                onOk: () => decide.mutateAsync(),
              })}>
              Quyết định và quyết toán
            </Button>
          )}
        </>
      )}
    </Drawer>
  )
}
