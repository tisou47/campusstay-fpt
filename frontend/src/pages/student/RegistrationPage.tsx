import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Col, Descriptions, Empty, Flex, Input, List, Modal, Popconfirm, Radio, Row, Space, Typography } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../../api/client'
import { APPLICATION_STATUS, APPLICATION_TYPE, json, type Application, type Invoice, type Registration, type RoomTypeOption } from '../../api/types'
import { InvoiceDetail, InvoiceStatusTag } from '../../components/InvoiceDetail'
import { PageHeader } from '../../components/ui/PageHeader'
import { QueryState } from '../../components/ui/QueryState'
import { StatusTag, toneFor } from '../../components/ui/StatusTag'
import { formatCountdown, useCountdown, type ServerTime } from '../../lib/countdown'
import { formatVnd } from '../../lib/format'
import { useApiError } from '../../lib/useApiError'
import { fmtDate } from '../TermsPage'
import { fmtDateTime } from './format'

const KEY = ['me', 'registration']

export function RegistrationPage() {
  const navigate = useNavigate()
  const query = useQuery({
    queryKey: KEY,
    queryFn: () => api<Registration>('/me/registration'),
    // While waiting for the transfer, ask again every 5 s so "Đã thanh toán" shows without a reload.
    refetchInterval: (q) => (q.state.data?.current?.status === 'PENDING_PAYMENT' ? 5000 : false),
  })
  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      {/* With a term, PhaseCard's heading names it. */}
      {!query.data?.term && <PageHeader title="Đăng ký phòng" />}
      <QueryState query={query} errorText="Không tải được thông tin đăng ký." isEmpty={(r) => !r.term}
        empty="Hiện chưa có kỳ nào mở đăng ký ký túc xá.">
        {(reg) => <RegistrationBody reg={reg} fetchedAt={query.dataUpdatedAt} onSurvey={() => navigate('/student/survey')} />}
      </QueryState>
    </Space>
  )
}

function RegistrationBody({ reg, fetchedAt: dataUpdatedAt, onSurvey }: { reg: Registration; fetchedAt: number; onSurvey: () => void }) {
  const [holding, setHolding] = useState<RoomTypeOption | null>(null)
  const [showOtherType, setShowOtherType] = useState(false)
  if (!reg.term) return null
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
          action={<Button size="small" onClick={onSurvey}>Làm khảo sát</Button>}
        />
      )}
      {reg.current ? (
        <CurrentApplication app={reg.current} server={{ now: reg.now, fetchedAt: dataUpdatedAt }} />
      ) : (
        <>
          {reg.phase === 'RENEWAL' && renewal && (
            <RenewalCard reg={reg} canOtherType={reg.roomTypes.some((t) => t.id === renewal.roomTypeId)} onOtherType={() => setShowOtherType(true)} />
          )}
          {reg.phase === 'RENEWAL' && !renewal && (
            <Alert type="info" showIcon title={`Đang trong đợt gia hạn, chỉ dành cho sinh viên đang ở kỳ trước. Đăng ký mới mở lúc ${fmtDateTime(reg.term.registrationOpenAt!)}.`} />
          )}
          {reg.phase === 'REGISTRATION' && roomTypes.length === 0 && (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Kỳ này chưa mở loại phòng nào. Hãy quay lại sau hoặc hỏi ban quản lý." />
          )}
          {roomTypes.length > 0 && (
            <Row gutter={[12, 12]}>
              {roomTypes.map((t) => (
                <Col xs={24} sm={12} key={t.id}>
                  <Card
                    size="small"
                    title={t.name}
                    style={{ height: '100%' }}
                  >
                    <div style={{ fontSize: 20, fontWeight: 700, fontVariantNumeric: 'tabular-nums', marginBottom: 8 }}>
                      {formatVnd(t.price)} <Typography.Text type="secondary" style={{ fontSize: 13, fontWeight: 400 }}>{reg.moveInOn ? 'từ ngày vào ở' : 'cả kỳ'}</Typography.Text>
                    </div>
                    <Flex wrap gap={4}>
                      <StatusTag tone={t.remaining > 0 ? 'success' : 'error'}>{t.remaining > 0 ? `Còn ${t.remaining} suất` : 'Hết suất'}</StatusTag>
                      <StatusTag tone="neutral">{t.capacity} giường</StatusTag>
                      <StatusTag tone="neutral">{t.hasAirConditioner ? 'Điều hòa' : 'Quạt'}</StatusTag>
                    </Flex>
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
  const label = reg.phase === 'RENEWAL' ? 'Đợt gia hạn' : reg.phase === 'REGISTRATION' ? (reg.moveInOn ? 'Đợt 2' : 'Đợt đăng ký mới') : null
  return (
    <div>
      <PageHeader title={`Đăng ký phòng kỳ ${reg.term!.name}`} />
      {label ? (
        <Space wrap style={{ marginTop: 4 }}>
          <StatusTag tone="info">{label}</StatusTag>
          <Typography.Text>đóng sau <Typography.Text strong>{formatCountdown(left)}</Typography.Text> ({fmtDateTime(reg.phaseClosesAt!)})</Typography.Text>
        </Space>
      ) : (
        <Typography.Text type="secondary">
          Hiện không trong đợt đăng ký.{reg.nextOpensAt ? ` Đợt tiếp theo mở lúc ${fmtDateTime(reg.nextOpensAt)}.` : ''}
        </Typography.Text>
      )}
      {reg.moveInOn && (
        <Typography.Paragraph style={{ margin: '4px 0 0' }}>
          Đợt 2, vào ở từ {fmtDate(reg.moveInOn)}, giá tính cho số ngày còn lại của kỳ.
        </Typography.Paragraph>
      )}
    </div>
  )
}

function RenewalCard({ reg, canOtherType, onOtherType }: { reg: Registration; canOtherType: boolean; onOtherType: () => void }) {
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
        description={canOtherType
          ? 'Bạn vẫn được đăng ký mới cùng loại phòng ngay trong đợt gia hạn.'
          // Dòng 19: BR-DK-03 allows only the old room type now; with no price this term there is nothing to pick.
          : `Loại phòng cũ chưa mở ở kỳ này. Đăng ký mới mở lúc ${fmtDateTime(reg.term!.registrationOpenAt!)}.`}
        action={canOtherType && <Button onClick={onOtherType}>Đăng ký loại phòng khác</Button>}
      />
    )
  }
  return (
    <Card title={`Giữ giường hiện tại ${r.bedLabel}`}>
      <Descriptions size="small" column={1}>
        <Descriptions.Item label="Loại phòng">{r.roomTypeName}</Descriptions.Item>
        <Descriptions.Item label="Giá cả kỳ">{r.price != null ? formatVnd(r.price) : '—'}</Descriptions.Item>
      </Descriptions>
      <Button type="primary" block style={{ marginTop: 8 }} loading={renew.isPending} disabled={!reg.eligible || reg.creditScore < reg.creditMinToRegister} onClick={() => renew.mutate()}>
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
      close()
    },
    onError: (e) => {
      onError(e)
      // Usually the last slot just went: show the count as it is now.
      qc.invalidateQueries({ queryKey: KEY })
    },
  })
  // Dòng 20: a choice made in one opening must not carry over to the next, however the box was closed.
  const close = () => {
    setMode('none')
    setCode('')
    onClose()
  }
  return (
    <Modal
      title={`Giữ chỗ: ${roomType?.name ?? ''}`}
      open={roomType !== null}
      onCancel={close}
      onOk={() => hold.mutate()}
      okText="Giữ chỗ"
      okButtonProps={{ disabled: mode === 'join' && code.trim().length !== 6 }}
      confirmLoading={hold.isPending}
      destroyOnHidden
    >
      <Typography.Paragraph>Bạn muốn ở cùng bạn bè? Nhóm chỉ là mong muốn, ban quản lý sẽ cố xếp các bạn vào cùng phòng.</Typography.Paragraph>
      <Radio.Group value={mode} onChange={(e) => setMode(e.target.value)}>
        {/* Each choice is a 44px row: a thumb lands on the words, not only on the 16px circle. */}
        <Space orientation="vertical" size={0}>
          <Radio value="none" style={{ minHeight: 44, alignItems: 'center' }}>Không theo nhóm</Radio>
          <Radio value="create" style={{ minHeight: 44, alignItems: 'center' }}>Tạo nhóm mới (nhận mã để gửi cho bạn bè)</Radio>
          <Radio value="join" style={{ minHeight: 44, alignItems: 'center' }}>Vào nhóm bằng mã</Radio>
        </Space>
      </Radio.Group>
      {mode === 'join' && (
        <Input
          style={{ marginTop: 12, maxWidth: 200 }}
          maxLength={6}
          aria-label="Mã nhóm"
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
    <Card title="Đơn đăng ký của bạn">
      <div style={{ marginBottom: 12 }}><StatusTag tone={toneFor(APPLICATION_STATUS[app.status].color)}>{APPLICATION_STATUS[app.status].label}</StatusTag></div>
      <Descriptions size="small" column={1}>
        <Descriptions.Item label="Loại đơn">{APPLICATION_TYPE[app.type]}</Descriptions.Item>
        <Descriptions.Item label="Loại phòng">{app.roomTypeName}</Descriptions.Item>
        {app.bedLabel && <Descriptions.Item label="Giường">{app.bedLabel}</Descriptions.Item>}
        <Descriptions.Item label={app.moveInOn ? 'Giá từ ngày vào ở' : 'Giá cả kỳ'}>{app.price != null ? formatVnd(app.price) : '—'}</Descriptions.Item>
        {app.moveInOn && <Descriptions.Item label="Ngày vào ở">{fmtDate(app.moveInOn)}</Descriptions.Item>}
        {pending && (
          <Descriptions.Item label="Hạn giữ chỗ">
            <span>còn <Typography.Text strong style={{ whiteSpace: 'nowrap' }}>{formatCountdown(left)}</Typography.Text> <span style={{ whiteSpace: 'nowrap' }}>({fmtDateTime(app.holdExpiresAt)})</span></span>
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
              <List.Item extra={<StatusTag tone={toneFor(APPLICATION_STATUS[m.status].color)}>{m.status === 'PENDING_PAYMENT' ? 'Chưa thanh toán' : APPLICATION_STATUS[m.status].label}</StatusTag>}>
                {m.fullName} ({m.studentCode}){m.leader && <> <StatusTag tone="warning">Trưởng nhóm</StatusTag></>}
              </List.Item>
            )}
          />
        </Card>
      ) : (
        canGroup && (
          <Flex wrap gap={8} style={{ marginTop: 8 }}>
            <Button onClick={() => group.mutate({ create: true })} loading={group.isPending}>Tạo nhóm</Button>
            <Input style={{ width: 140, flex: 'none' }} maxLength={6} aria-label="Mã nhóm" placeholder="Mã nhóm" value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} />
            <Button disabled={code.trim().length !== 6} onClick={() => group.mutate({ code })}>Vào nhóm</Button>
          </Flex>
        )
      )}

      {pending && (
        <Popconfirm title="Hủy đơn và trả lại suất?" okText="Hủy đơn" cancelText="Giữ đơn" onConfirm={() => cancel.mutate()}>
          <Button danger style={{ marginTop: 16 }} loading={cancel.isPending}>Hủy đơn</Button>
        </Popconfirm>
      )}
    </Card>
  )
}

/** The invoice and QR while the hold waits for money; afterwards, what was paid leads to. */
function ApplicationPayment({ app, server }: { app: Application; server: ServerTime }) {
  const pending = app.status === 'PENDING_PAYMENT'
  const query = useQuery({
    queryKey: ['me', 'invoices'],
    queryFn: () => api<Invoice[]>('/me/invoices'),
    refetchInterval: pending ? 5000 : false,
  })
  const box = { margin: '12px 0' }
  if (app.status === 'ALLOCATED') {
    return <Alert style={box} type="success" showIcon title="Đã thanh toán" description={app.bedLabel ? `Bạn giữ giường ${app.bedLabel}` : 'Bạn đã được xếp giường'} />
  }
  if (app.status === 'PAID_WAITING_ALLOCATION') {
    return <Alert style={box} type="success" showIcon title="Đã thanh toán" description={`Chờ xếp phòng${app.note ? ` — ${app.note}` : ''}`} />
  }
  if (app.status === 'LATE_PAYMENT_HOLD') {
    return <Alert style={box} type="warning" showIcon title="Bạn đã trả sau hạn giữ chỗ và loại phòng này đã hết suất" description="Quản lý KTX sẽ hoàn lại tiền cho bạn." />
  }
  if (!pending) return null
  return (
    <QueryState query={query} errorText="Không tải được hóa đơn.">
      {(invoices) => {
        const invoice = invoices.find((i) => i.applicationId === app.id)
        return invoice && (
          <Card size="small" type="inner" style={box} title={`Hóa đơn ${invoice.code}`} extra={<InvoiceStatusTag status={invoice.status} paidAmount={invoice.paidAmount} />}>
            <InvoiceDetail invoice={invoice} server={server} />
          </Card>
        )
      }}
    </QueryState>
  )
}
