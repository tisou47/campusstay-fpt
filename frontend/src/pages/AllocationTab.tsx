import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Card, Col, Descriptions, Drawer, Empty, Modal, Row, Select, Space, Statistic, Switch, Typography } from 'antd'
import { RoomExplanation } from '../components/RoomExplanation'
import { DataTable } from '../components/ui/DataTable'
import { StatusTag, toneFor } from '../components/ui/StatusTag'
import { useState } from 'react'
import { ApiErrorResponse, api } from '../api/client'
import {
  BATCH_STATUS,
  GENDER_LABEL,
  json,
  type AllocationBatch,
  type AllocationCluster,
  type AllocationRoom,
  type AssignableBed,
  type ClockInfo,
  type Gender,
  type RoomType,
  type Unplaced,
} from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { useCountdown } from '../lib/countdown'
import { useApiError } from '../lib/useApiError'
import { fmtDateTime } from './TermsPage'

type Filters = { roomTypeId?: number; gender?: Gender; splitOversizedGroups: boolean }

const pct = (r: number) => `${Math.round(r * 1000) / 10}%`
const score = (s: number | null) => (s == null ? '—' : s.toFixed(1))

/** Term detail tab "Xếp phòng": preview → inspect → commit; exceptions are assigned by hand (spec slice 6 §7.2). */
export function AllocationTab({ termId, renewalCloseAt }: { termId: number; renewalCloseAt: string | null }) {
  const canEdit = useHasRole('DORM_MANAGER')
  const qc = useQueryClient()
  const onError = useApiError()
  const { message, modal } = App.useApp()
  const [filters, setFilters] = useState<Filters>({ splitOversizedGroups: false })
  const [selected, setSelected] = useState<number>()
  // BA ruling: batch allocation waits until the renewal window closes (server time; manual assign stays allowed).
  const clock = useQuery({ queryKey: ['clock'], queryFn: () => api<ClockInfo>('/clock') })
  const left = useCountdown(clock.data ? renewalCloseAt : null, { now: clock.data?.now ?? '', fetchedAt: clock.dataUpdatedAt })
  const renewalOpen = clock.data ? left > 0 : renewalCloseAt != null // disabled until the server time is known

  const { data: roomTypes } = useQuery({ queryKey: ['room-types'], queryFn: () => api<RoomType[]>('/admin/room-types') })
  const batches = useQuery({
    queryKey: ['terms', termId, 'allocation-batches'],
    queryFn: () => api<AllocationBatch[]>(`/admin/terms/${termId}/allocation-batches`),
  })
  const batchId = selected ?? batches.data?.[0]?.id
  const { data: batch } = useQuery({
    queryKey: ['allocation-batches', batchId],
    queryFn: () => api<AllocationBatch>(`/admin/allocation-batches/${batchId}`),
    enabled: batchId != null,
  })
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['terms', termId, 'allocation-batches'] })
    qc.invalidateQueries({ queryKey: ['allocation-batches'] })
    qc.invalidateQueries({ queryKey: ['terms', termId, 'quota'] })
    qc.invalidateQueries({ queryKey: ['assignable-beds'] })
  }

  const preview = useMutation({
    mutationFn: (f: Filters) => api<AllocationBatch>(`/admin/terms/${termId}/allocation-batches`, json('POST', f)),
    onSuccess: (b) => {
      setSelected(b.id)
      refresh()
      message.success('Đã tạo bản xem trước')
    },
    onError,
  })
  const commit = useMutation({
    mutationFn: (id: number) => api<AllocationBatch>(`/admin/allocation-batches/${id}/commit`, { method: 'POST' }),
    onSuccess: (b) => {
      refresh()
      message.success(`Đã xác nhận: tạo ${b.bookingCount} booking, đã gửi email cho sinh viên`)
    },
    onError: (e) => {
      refresh() // a STALE_PREVIEW turns the batch STALE: show the "Chạy lại" banner
      if (!(e instanceof ApiErrorResponse && e.code === 'STALE_PREVIEW')) onError(e)
    },
  })
  const discard = useMutation({
    mutationFn: (id: number) => api(`/admin/allocation-batches/${id}/discard`, { method: 'POST' }),
    onSuccess: refresh,
    onError,
  })

  const rerun = (b: AllocationBatch) =>
    preview.mutate({ roomTypeId: b.roomTypeId ?? undefined, gender: b.gender ?? undefined, splitOversizedGroups: b.options.splitOversizedGroups })

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      {canEdit && (
        <Space wrap>
          <Select
            allowClear
            placeholder="Mọi loại phòng"
            style={{ width: 220 }}
            value={filters.roomTypeId}
            onChange={(v) => setFilters({ ...filters, roomTypeId: v })}
            options={roomTypes?.filter((t) => t.active).map((t) => ({ value: t.id, label: `${t.code} — ${t.name}` }))}
          />
          <Select
            allowClear
            placeholder="Cả nam và nữ"
            style={{ width: 140 }}
            value={filters.gender}
            onChange={(v) => setFilters({ ...filters, gender: v })}
            options={(['MALE', 'FEMALE'] as Gender[]).map((g) => ({ value: g, label: GENDER_LABEL[g] }))}
          />
          <Space>
            <Switch checked={filters.splitOversizedGroups} onChange={(v) => setFilters({ ...filters, splitOversizedGroups: v })} />
            Cho phép tách nhóm quá lớn
          </Space>
          <Button type="primary" disabled={renewalOpen} loading={preview.isPending} onClick={() => preview.mutate(filters)}>
            Xem trước
          </Button>
        </Space>
      )}

      {canEdit && renewalOpen && (
        <Alert
          type="info"
          showIcon
          title={`Chưa thể xếp phòng: đợt gia hạn chưa đóng (đóng lúc ${fmtDateTime(renewalCloseAt)}). Vẫn xếp tay được từng sinh viên.`}
        />
      )}
      {!batch && <Empty description="Chưa có bản xếp phòng nào cho kỳ này" />}
      {batch && (
        <Card
          size="small"
          title={
            <Space wrap>
              Bản #{batch.id}
              <StatusTag tone={toneFor(BATCH_STATUS[batch.status].color)}>{BATCH_STATUS[batch.status].label}</StatusTag>
              <Typography.Text type="secondary">
                {fmtDateTime(batch.createdAt)} · {batch.bookingCount} sẽ xếp · {batch.exceptionCount} ngoại lệ
                {batch.options.splitOversizedGroups && ' · cho phép tách nhóm'}
              </Typography.Text>
            </Space>
          }
          extra={
            canEdit &&
            batch.status === 'PREVIEW' && (
              <Space>
                <Button onClick={() => discard.mutate(batch.id)} loading={discard.isPending}>
                  Bỏ bản này
                </Button>
                <Button
                  type="primary"
                  loading={commit.isPending}
                  onClick={() =>
                    modal.confirm({
                      title: 'Xác nhận xếp phòng?',
                      content: `Hệ thống sẽ tạo ${batch.bookingCount} booking, công bố kết quả cho sinh viên và gửi email. Muốn chỉnh sau đó thì dùng đổi phòng.`,
                      okText: 'Xác nhận',
                      onOk: () => commit.mutateAsync(batch.id).catch(() => undefined),
                    })
                  }
                >
                  Xác nhận xếp phòng
                </Button>
              </Space>
            )
          }
        >
          {batch.status === 'STALE' && (
            <Alert
              type="warning"
              showIcon
              style={{ marginBottom: 16 }}
              title="Dữ liệu đã thay đổi kể từ lúc xem trước (có đơn mới thanh toán, giường bị khóa, xếp tay…), hãy chạy lại."
              action={
                canEdit && (
                  <Button size="small" type="primary" disabled={renewalOpen} loading={preview.isPending} onClick={() => rerun(batch)}>
                    Chạy lại
                  </Button>
                )
              }
            />
          )}
          {batch.result?.clusters.length === 0 && <Empty description="Không có đơn nào chờ xếp phòng trong phạm vi này" />}
          {batch.result?.clusters.map((c) => (
            <ClusterCard key={`${c.roomTypeId}-${c.gender}`} batchId={batch.id} cluster={c} canAssign={canEdit} onAssigned={refresh} />
          ))}
        </Card>
      )}

      <Card size="small" title="Lịch sử các bản">
        <DataTable
          rowKey="id"
          size="small"
          loading={batches.isLoading}
          dataSource={batches.data}
          pagination={{ pageSize: 5 }}
          onRow={(b) => ({ onClick: () => setSelected(b.id), style: { cursor: 'pointer', fontWeight: b.id === batchId ? 600 : undefined } })}
          columns={[
            { title: 'Bản', dataIndex: 'id', render: (id: number) => `#${id}` },
            { title: 'Trạng thái', dataIndex: 'status', render: (s: AllocationBatch['status']) => <StatusTag tone={toneFor(BATCH_STATUS[s].color)}>{BATCH_STATUS[s].label}</StatusTag> },
            { title: 'Người tạo', dataIndex: 'createdBy' },
            { title: 'Lúc tạo', dataIndex: 'createdAt', render: fmtDateTime },
            { title: 'Xếp / ngoại lệ', render: (_: unknown, b: AllocationBatch) => `${b.bookingCount} / ${b.exceptionCount}` },
            { title: 'Xác nhận lúc', dataIndex: 'committedAt', render: fmtDateTime },
          ]}
        />
      </Card>
    </Space>
  )
}

function ClusterCard({ batchId, cluster: c, canAssign, onAssigned }: { batchId: number; cluster: AllocationCluster; canAssign: boolean; onAssigned: () => void }) {
  const [room, setRoom] = useState<AllocationRoom | null>(null)
  const [assigning, setAssigning] = useState<Unplaced | null>(null)
  const [assigned, setAssigned] = useState<number[]>([])
  const name = (id: number) => {
    const s = c.students[id]
    return s ? `${s.fullName} (${s.studentCode})` : `#${id}`
  }
  const r = c.report
  return (
    <Card type="inner" size="small" style={{ marginBottom: 16 }} title={`${c.roomTypeCode} — ${c.roomTypeName} · ${GENDER_LABEL[c.gender]}`}>
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col xs={12} md={6}><Statistic title="Tỷ lệ lấp đầy" value={pct(r.occupancyRate)} /></Col>
        <Col xs={12} md={6}><Statistic title="Điểm tương thích TB" value={score(r.avgScore)} /></Col>
        <Col xs={12} md={6}><Statistic title="Đã xếp / cần xếp" value={`${r.placed} / ${r.toPlace}`} /></Col>
        <Col xs={12} md={6}><Statistic title="Ngoại lệ" value={c.exceptions.length} styles={{ content: c.exceptions.length ? { color: '#cf1322' } : undefined }} /></Col>
      </Row>
      <Typography.Paragraph type="secondary">
        Giường trống trước khi xếp: {r.freeBedsBefore} · Phòng còn lẻ chỗ: {r.partialRooms} · Nhóm giữ nguyên {r.groupsKept}, bị tách{' '}
        {r.groupsSplit}, ngoại lệ {r.groupsException}. Bấm vào một phòng để xem lý do ghép.
      </Typography.Paragraph>
      <DataTable
        rowKey="roomId"
        size="small"
        dataSource={c.rooms}
        pagination={c.rooms.length > 10 ? { pageSize: 10 } : false}
        onRow={(x) => ({ onClick: () => setRoom(x), style: { cursor: 'pointer', background: '#fff7e6' } })}
        columns={[
          { title: 'Phòng', dataIndex: 'label' },
          { title: 'Đang ở sẵn', render: (_: unknown, x: AllocationRoom) => x.occupantIds.length },
          { title: 'Người mới', render: (_: unknown, x: AllocationRoom) => <StatusTag tone="warning">+{x.newcomerIds.length}</StatusTag> },
          { title: 'Điểm TB phòng', dataIndex: 'avgScore', align: 'right', render: score },
        ]}
      />
      {c.exceptions.length > 0 && (
        <>
          <Typography.Title level={5}>Ngoại lệ</Typography.Title>
          <DataTable
            rowKey="applicationId"
            size="small"
            dataSource={c.exceptions}
            pagination={false}
            columns={[
              { title: 'Sinh viên', render: (_: unknown, e: Unplaced) => name(e.studentId) },
              { title: 'Mã', dataIndex: 'code', render: (code: string) => <StatusTag tone="error">{code}</StatusTag> },
              { title: 'Lý do', dataIndex: 'message' },
              {
                title: '',
                render: (_: unknown, e: Unplaced) =>
                  assigned.includes(e.applicationId) ? (
                    <StatusTag tone="success">Đã xếp tay</StatusTag>
                  ) : (
                    canAssign && <Button size="small" onClick={() => setAssigning(e)}>Xếp tay</Button>
                  ),
              },
            ]}
          />
        </>
      )}
      <RoomDrawer batchId={batchId} canExplain={canAssign} cluster={c} room={room} name={name} onClose={() => setRoom(null)} />
      <AssignModal
        target={assigning}
        name={assigning ? name(assigning.studentId) : ''}
        onClose={() => setAssigning(null)}
        onDone={(id) => {
          setAssigned([...assigned, id])
          setAssigning(null)
          onAssigned()
        }}
      />
    </Card>
  )
}

function RoomDrawer({ batchId, canExplain, cluster: c, room, name, onClose }: { batchId: number; canExplain: boolean; cluster: AllocationCluster; room: AllocationRoom | null; name: (id: number) => string; onClose: () => void }) {
  if (!room) return null
  const placements = c.placements.filter((p) => p.roomId === room.roomId)
  const newcomers = new Set(room.newcomerIds)
  // Each pair once: newcomer–occupant, and newcomer–newcomer with the smaller id first.
  const pairs = placements.flatMap((p) =>
    p.pairs.filter((x) => !newcomers.has(x.otherStudentId) || p.studentId < x.otherStudentId).map((x) => ({ a: p.studentId, ...x })),
  )
  return (
    <Drawer open size={640} title={`Phòng ${room.label} · điểm TB ${score(room.avgScore)}`} onClose={onClose}>
      <Descriptions column={1} size="small" bordered>
        {room.occupantIds.map((id) => (
          <Descriptions.Item key={id} label={name(id)}>
            Đang ở sẵn
          </Descriptions.Item>
        ))}
        {placements.map((p) => (
          <Descriptions.Item key={p.studentId} label={name(p.studentId)}>
            <StatusTag tone="warning">Mới</StatusTag> {c.bedLabels[p.bedSpaceId]} — {p.reason}
            {p.score != null && ` · điểm TB với bạn cùng phòng ${score(p.score)}`}
          </Descriptions.Item>
        ))}
      </Descriptions>
      <Typography.Title level={5} style={{ marginTop: 16 }}>
        Điểm từng cặp
      </Typography.Title>
      <DataTable
        rowKey={(x) => `${x.a}-${x.otherStudentId}`}
        size="small"
        pagination={false}
        dataSource={pairs}
        columns={[
          { title: 'Sinh viên', render: (_: unknown, x: (typeof pairs)[number]) => name(x.a) },
          { title: 'Với', render: (_: unknown, x: (typeof pairs)[number]) => name(x.otherStudentId) },
          { title: 'Lối sống', dataIndex: 'lifestyle', align: 'right', render: score },
          { title: 'Cùng khóa', dataIndex: 'sameCohort', render: (b: boolean) => (b ? '✓' : '—') },
          { title: 'Cùng ngành', dataIndex: 'sameMajor', render: (b: boolean) => (b ? '✓' : '—') },
          { title: 'Tổng', dataIndex: 'total', align: 'right', render: (t: number) => <b>{score(t)}</b> },
        ]}
      />
      <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>
        Tổng = trọng số lối sống × điểm lối sống + trọng số khóa nếu cùng khóa + trọng số ngành nếu cùng ngành (Cấu hình → Ghép phòng).
        Lối sống 50 = một trong hai chưa làm khảo sát.
      </Typography.Paragraph>
      {canExplain && (
        <RoomExplanation
          key={`${batchId}-${room.roomId}`} // another room starts afresh
          batchId={batchId}
          roomId={room.roomId}
          surveyed={[...room.occupantIds, ...room.newcomerIds].filter((id) => c.students[id]?.surveyed !== false).length}
          name={name}
        />
      )}
    </Drawer>
  )
}

export function AssignModal({ target, name, onClose, onDone }: { target: Pick<Unplaced, 'applicationId'> | null; name: string; onClose: () => void; onDone: (applicationId: number) => void }) {
  const onError = useApiError()
  const { message } = App.useApp()
  const [bed, setBed] = useState<number>()
  const beds = useQuery({
    queryKey: ['assignable-beds', target?.applicationId],
    queryFn: () => api<AssignableBed[]>(`/admin/applications/${target!.applicationId}/assignable-beds`),
    enabled: target != null,
  })
  const assign = useMutation({
    mutationFn: () => api(`/admin/applications/${target!.applicationId}/assign`, json('POST', { bedSpaceId: bed })),
    onSuccess: () => {
      message.success(`Đã xếp ${name}`)
      onDone(target!.applicationId)
    },
    onError,
  })
  return (
    <Modal
      open={target != null}
      title={`Xếp tay: ${name}`}
      okText="Xếp vào giường này"
      okButtonProps={{ disabled: bed == null, loading: assign.isPending }}
      onOk={() => assign.mutate()}
      onCancel={onClose}
      afterClose={() => setBed(undefined)}
    >
      <Typography.Paragraph type="secondary">
        Chỉ hiện giường trống đúng loại phòng và giới tính của đơn. Xếp tay làm các bản xem trước của kỳ thành “Đã cũ”.
      </Typography.Paragraph>
      <Select
        showSearch
        style={{ width: '100%' }}
        placeholder="Chọn giường trống"
        loading={beds.isLoading}
        value={bed}
        onChange={setBed}
        optionFilterProp="label"
        options={beds.data?.map((b) => ({ value: b.bedSpaceId, label: `${b.label} (${b.occupants} người đang ở)` }))}
      />
    </Modal>
  )
}
