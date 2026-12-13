import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Col, Descriptions, Empty, Input, List, Modal, Popconfirm, Radio, Row, Space, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../../api/client'
import { APPLICATION_STATUS, APPLICATION_TYPE, json, type Application, type Invoice, type Registration, type RoomTypeOption } from '../../api/types'
import { InvoiceDetail, InvoiceStatusTag } from '../../components/InvoiceDetail'
import { formatCountdown, useCountdown, type ServerTime } from '../../lib/countdown'
import { formatVnd } from '../../lib/format'
import { useApiError } from '../../lib/useApiError'
import { fmtDateTime } from './format'

const KEY = ['me', 'registration']

export function RegistrationPage() {
  const navigate = useNavigate()
  const { data: reg, isLoading, dataUpdatedAt } = useQuery({
    queryKey: KEY,
    queryFn: () => api<Registration>('/me/registration'),
    // While waiting for the transfer, ask again every 5 s so "Đã thanh toán" shows without a reload.
    refetchInterval: (q) => (q.state.data?.current?.status === 'PENDING_PAYMENT' ? 5000 : false),
  })
  const [holding, setHolding] = useState<RoomTypeOption | null>(null)
  const [showOtherType, setShowOtherType] = useState(false)

  if (isLoading || !reg) return <Card loading />
  if (!reg.term) return <Card><Empty description="Hiện chưa có kỳ nào mở đăng ký ký túc xá." /></Card>

  const renewal = reg.renewal
  const lowCredit = reg.creditScore < reg.creditMinToRegister
  // In the renewal window only a renewer whose old bed cannot be kept may hold a slot, of that same room type.
  const roomTypes =
    reg.phase === 'REGISTRATION'
      ? reg.roomTypes
      : reg.phase === 'RENEWAL' && renewal && !renewal.eligible && showOtherType
        ? reg.roomTypes.filter((t) => t.id === renewal.roomTypeId)
        : []

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <PhaseCard reg={reg} server={{ now: reg.now, fetchedAt: dataUpdatedAt }} />
      {!reg.eligible && <Alert type="error" showIcon title="Chỉ sinh viên đang học mới được đăng ký ở ký túc xá." />}
      {lowCredit && !reg.current && (
        <Alert type="error" showIcon title={`Điểm uy tín của bạn là ${reg.creditScore}, dưới mức tối thiểu ${reg.creditMinToRegister} để đăng ký ở KTX.`} />
      )}
      {!reg.surveyDone && (
        <Alert
          type="info"
          showIcon
          title="Bạn chưa làm khảo sát thói quen sinh hoạt. Không bắt buộc, nhưng giúp ghép bạn cùng phòng hợp với bạn."
          action={<Button size="small" onClick={() => navigate('/student/survey')}>Làm khảo sát</Button>}
        />
      )}
      {reg.current ? (
        <CurrentApplication app={reg.current} server={{ now: reg.now, fetchedAt: dataUpdatedAt }} />
      ) : (
        <>
          {reg.phase === 'RENEWAL' && renewal && (
            <RenewalCard reg={reg} onOtherType={() => setShowOtherType(true)} />
          )}
          {reg.phase === 'RENEWAL' && !renewal && (
            <Alert type="info" showIcon title={`Đang trong đợt gia hạn, chỉ dành cho sinh viên đang ở kỳ trước. Đăng ký mới mở lúc ${fmtDateTime(reg.term.registrationOpenAt!)}.`} />
          )}
          {roomTypes.length > 0 && (
            <Row gutter={[12, 12]}>
              {roomTypes.map((t) => (
                <Col xs={24} sm={12} key={t.id}>
                  <Card
                    size="small"
                    title={t.name}
                    style={{ opacity: t.remaining > 0 ? 1 : 0.5 }}
                    extra={<Typography.Text strong>{formatVnd(t.price)}</Typography.Text>}
                  >
                    <Space wrap>
                      <Tag>{t.capacity} giường</Tag>
                      {t.hasAirConditioner ? <Tag color="blue">Điều hòa</Tag> : <Tag>Quạt</Tag>}
                      <Tag color={t.remaining > 0 ? 'green' : 'red'}>{t.remaining > 0 ? `Còn ${t.remaining} suất` : 'Hết suất'}</Tag>
                    </Space>
                    {t.description && <Typography.Paragraph type="secondary" style={{ margin: '8px 0 0' }}>{t.description}</Typography.Paragraph>}
                    <Button type="primary" block style={{ marginTop: 12 }} disabled={t.remaining <= 0 || !reg.eligible || lowCredit} onClick={() => setHolding(t)}>
                      Giữ chỗ
                    </Button>
                  </Card>
                </Col>
              ))}
            </Row>
          )}
        </>
      )}
      <HoldModal roomType={holding} termId={reg.term.id} onClose={() => setHolding(null)} />
    </Space>
  )
}

function PhaseCard({ reg, server }: { reg: Registration; server: ServerTime }) {
  const qc = useQueryClient()
  const left = useCountdown(reg.phaseClosesAt, server, () => qc.invalidateQueries({ queryKey: KEY }))
  const label = reg.phase === 'RENEWAL' ? 'Đợt gia hạn' : reg.phase === 'REGISTRATION' ? 'Đợt đăng ký mới' : null
  return (
    <Card>
      <Typography.Title level={4} style={{ marginTop: 0 }}>Đăng ký phòng kỳ {reg.term!.name}</Typography.Title>
      {label ? (
        <Space wrap>
          <Tag color="blue">{label}</Tag>
          <Typography.Text>đóng sau <Typography.Text strong>{formatCountdown(left)}</Typography.Text> ({fmtDateTime(reg.phaseClosesAt!)})</Typography.Text>
        </Space>
      ) : (
        <Typography.Text type="secondary">
          Hiện không trong đợt đăng ký.{reg.nextOpensAt ? ` Đợt tiếp theo mở lúc ${fmtDateTime(reg.nextOpensAt)}.` : ''}
        </Typography.Text>
      )}
    </Card>
  )
}

function RenewalCard({ reg, onOtherType }: { reg: Registration; onOtherType: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const r = reg.renewal!
  const renew = useMutation({
    mutationFn: () => api<Application>('/me/applications', json('POST', { type: 'RENEWAL', termId: reg.term!.id })),
    onSuccess: () => {
      message.success('Đã giữ giường cũ cho bạn')
      qc.invalidateQueries({ queryKey: ['me'] })
    },
    onError,
  })
  if (!r.eligible) {
    return (
      <Alert
        type="warning"
        showIcon
        title={`Không gia hạn được giường ${r.bedLabel}: ${r.reason}.`}
        description="Bạn vẫn được đăng ký mới cùng loại phòng ngay trong đợt gia hạn."
        action={<Button onClick={onOtherType}>Đăng ký loại phòng khác</Button>}
      />
    )
  }
  return (
    <Card title={`Giữ giường hiện tại ${r.bedLabel}`}>
      <Descriptions size="small" column={1}>
        <Descriptions.Item label="Loại phòng">{r.roomTypeName}</Descriptions.Item>
        <Descriptions.Item label="Giá cả kỳ">{r.price != null ? formatVnd(r.price) : '—'}</Descriptions.Item>
      </Descriptions>
      <Button type="primary" loading={renew.isPending} disabled={!reg.eligible || reg.creditScore < reg.creditMinToRegister} onClick={() => renew.mutate()}>
        Gia hạn
      </Button>
    </Card>
  )
}

function HoldModal({ roomType, termId, onClose }: { roomType: RoomTypeOption | null; termId: number; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const [mode, setMode] = useState<'none' | 'create' | 'join'>('none')
  const [code, setCode] = useState('')
  const hold = useMutation({
    mutationFn: () =>
      api<Application>('/me/applications', json('POST', {
        type: 'NEW',
        termId,
        roomTypeId: roomType!.id,
        group: mode === 'create' ? { create: true } : mode === 'join' ? { code } : undefined,
      })),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['me'] })
      setMode('none')
      setCode('')
      onClose()
    },
    onError,
  })
  return (
    <Modal
      title={`Giữ chỗ: ${roomType?.name ?? ''}`}
      open={roomType !== null}
      onCancel={onClose}
      onOk={() => hold.mutate()}
      okText="Giữ chỗ"
      okButtonProps={{ disabled: mode === 'join' && code.trim().length !== 6 }}
      confirmLoading={hold.isPending}
      destroyOnHidden
    >
      <Typography.Paragraph>Bạn muốn ở cùng bạn bè? Nhóm chỉ là mong muốn, ban quản lý sẽ cố xếp các bạn vào cùng phòng.</Typography.Paragraph>
      <Radio.Group value={mode} onChange={(e) => setMode(e.target.value)}>
        <Space orientation="vertical">
          <Radio value="none">Không theo nhóm</Radio>
          <Radio value="create">Tạo nhóm mới (nhận mã để gửi cho bạn bè)</Radio>
          <Radio value="join">Vào nhóm bằng mã</Radio>
        </Space>
      </Radio.Group>
      {mode === 'join' && (
        <Input
          style={{ marginTop: 12, width: 200 }}
          maxLength={6}
          placeholder="Mã 6 ký tự"
          value={code}
          onChange={(e) => setCode(e.target.value.toUpperCase())}
        />
      )}
    </Modal>
  )
}

function CurrentApplication({ app, server }: { app: Application; server: ServerTime }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [code, setCode] = useState('')
  const refresh = () => qc.invalidateQueries({ queryKey: ['me'] })
  const left = useCountdown(app.holdExpiresAt, server, refresh)
  const cancel = useMutation({
    mutationFn: () => api(`/me/applications/${app.id}/cancel`, { method: 'POST' }),
    onSuccess: () => {
      message.success('Đã hủy đơn')
      refresh()
    },
    onError,
  })
  const group = useMutation({
    mutationFn: (body: { create: true } | { code: string } | null) =>
      body ? api(`/me/applications/${app.id}/group`, json('POST', body)) : api(`/me/applications/${app.id}/group`, { method: 'DELETE' }),
    onSuccess: () => {
      setCode('')
      refresh()
    },
    onError,
  })
  const pending = app.status === 'PENDING_PAYMENT'
  const canGroup = app.type === 'NEW' && (pending || app.status === 'PAID_WAITING_ALLOCATION')

  return (
    <Card title="Đơn đăng ký của bạn" extra={<Tag color={APPLICATION_STATUS[app.status].color}>{APPLICATION_STATUS[app.status].label}</Tag>}>
      <Descriptions size="small" column={1}>
        <Descriptions.Item label="Loại đơn">{APPLICATION_TYPE[app.type]}</Descriptions.Item>
        <Descriptions.Item label="Loại phòng">{app.roomTypeName}</Descriptions.Item>
        {app.bedLabel && <Descriptions.Item label="Giường">{app.bedLabel}</Descriptions.Item>}
        <Descriptions.Item label="Giá cả kỳ">{app.price != null ? formatVnd(app.price) : '—'}</Descriptions.Item>
        {pending && (
          <Descriptions.Item label="Hạn giữ chỗ">
            {'còn '}<Typography.Text strong>{formatCountdown(left)}</Typography.Text> ({fmtDateTime(app.holdExpiresAt)})
          </Descriptions.Item>
        )}
      </Descriptions>
      <ApplicationPayment app={app} server={server} />

      {app.group ? (
        <Card size="small" type="inner" title={<Space>Nhóm <Typography.Text copyable strong>{app.group.code}</Typography.Text></Space>}
          extra={canGroup && (
            <Popconfirm title="Rời nhóm?" onConfirm={() => group.mutate(null)}>
              <Button size="small">Rời nhóm</Button>
            </Popconfirm>
          )}
        >
          <List
            size="small"
            dataSource={app.group.members}
            renderItem={(m) => (
              <List.Item extra={<Tag color={APPLICATION_STATUS[m.status].color}>{m.status === 'PENDING_PAYMENT' ? 'Chưa thanh toán' : APPLICATION_STATUS[m.status].label}</Tag>}>
                {m.fullName} ({m.studentCode}){m.leader && <Tag style={{ marginLeft: 8 }} color="gold">Trưởng nhóm</Tag>}
              </List.Item>
            )}
          />
        </Card>
      ) : (
        canGroup && (
          <Space wrap style={{ marginTop: 8 }}>
            <Button onClick={() => group.mutate({ create: true })} loading={group.isPending}>Tạo nhóm</Button>
            <Input style={{ width: 140 }} maxLength={6} placeholder="Mã nhóm" value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} />
            <Button disabled={code.trim().length !== 6} onClick={() => group.mutate({ code })}>Vào nhóm</Button>
          </Space>
        )
      )}

      {pending && (
        <Popconfirm title="Hủy đơn và trả lại suất?" onConfirm={() => cancel.mutate()}>
          <Button danger style={{ marginTop: 16 }} loading={cancel.isPending}>Hủy đơn</Button>
        </Popconfirm>
      )}
    </Card>
  )
}

/** The invoice and QR while the hold waits for money; afterwards, what was paid leads to. */
function ApplicationPayment({ app, server }: { app: Application; server: ServerTime }) {
  const pending = app.status === 'PENDING_PAYMENT'
  const { data: invoices } = useQuery({
    queryKey: ['me', 'invoices'],
    queryFn: () => api<Invoice[]>('/me/invoices'),
    refetchInterval: pending ? 5000 : false,
  })
  const invoice = invoices?.find((i) => i.applicationId === app.id)
  const box = { margin: '12px 0' }
  if (app.status === 'ALLOCATED') {
    return <Alert style={box} type="success" showIcon title="Đã thanh toán" description={app.bedLabel ? `Bạn giữ giường ${app.bedLabel}` : 'Bạn đã được xếp giường'} />
  }
  if (app.status === 'PAID_WAITING_ALLOCATION') {
    return <Alert style={box} type="success" showIcon title="Đã thanh toán" description={`Chờ xếp phòng${app.note ? ` — ${app.note}` : ''}`} />
  }
  if (app.status === 'LATE_PAYMENT_HOLD') {
    return <Alert style={box} type="warning" showIcon title="Bạn đã trả sau hạn giữ chỗ và loại phòng này đã hết suất" description="Kế toán sẽ hoàn lại tiền cho bạn." />
  }
  if (!pending || !invoice) return null
  return (
    <Card size="small" type="inner" style={box} title={`Hóa đơn ${invoice.code}`} extra={<InvoiceStatusTag status={invoice.status} paidAmount={invoice.paidAmount} />}>
      <InvoiceDetail invoice={invoice} server={server} />
    </Card>
  )
}
