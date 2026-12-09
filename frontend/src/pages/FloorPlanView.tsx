import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Card, Empty, Flex, Form, Input, Modal, Select, Space, Statistic, Tag, Tooltip, Typography } from 'antd'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { BED_STATUS, GENDER_LABEL, json, type Bed, type FloorPlan, type Room } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { useApiError } from '../lib/useApiError'
import { RoomFormModal, useCatalogs } from './RoomFormModal'

const bedStatusOptions = Object.entries(BED_STATUS).map(([value, s]) => ({ value, label: s.label }))

export function FloorPlanView() {
  const { buildings } = useCatalogs()
  const [buildingId, setBuildingId] = useState<number>()
  const [room, setRoom] = useState<Room | null>(null)
  const [bed, setBed] = useState<Bed | null>(null)
  const canEdit = useHasRole('DORM_MANAGER')
  const selected = buildingId ?? buildings[0]?.id

  const { data } = useQuery({
    queryKey: ['floor-plan', selected],
    queryFn: () => api<FloorPlan>(`/admin/buildings/${selected}/floor-plan`),
    enabled: selected !== undefined,
  })

  return (
    <>
      <Space style={{ marginBottom: 16 }} wrap>
        <Select
          style={{ width: 240 }}
          value={selected}
          onChange={setBuildingId}
          options={buildings.map((b) => ({ value: b.id, label: `${b.code} — ${b.name}` }))}
          placeholder="Chọn tòa"
        />
        {data && (
          <>
            <Statistic title="Tổng giường" value={data.totalBeds} />
            <Statistic title="Sẵn sàng" value={data.activeBeds} styles={{ content: { color: '#389e0d' } }} />
            <Statistic title="Bảo trì" value={data.maintenanceBeds} styles={{ content: { color: '#d46b08' } }} />
            <Statistic title="Dành cho cán bộ" value={data.staffOnlyBeds} styles={{ content: { color: '#0958d9' } }} />
          </>
        )}
      </Space>
      {data && !data.buildingActive && <Typography.Paragraph type="warning">Tòa đang vô hiệu hóa: không tính vào sức chứa.</Typography.Paragraph>}
      {data?.floors.length === 0 && <Empty description="Tòa chưa có phòng" />}
      {data?.floors.map((f) => (
        <div key={f.floor} style={{ marginBottom: 16 }}>
          <Typography.Title level={5}>Tầng {f.floor}</Typography.Title>
          <Flex wrap gap={12}>
            {f.rooms.map((r) => (
              <Card
                key={r.id}
                size="small"
                style={{ width: 200, opacity: r.status === 'INACTIVE' ? 0.5 : 1 }}
                title={
                  canEdit ? (
                    <Typography.Link onClick={() => setRoom(r)}>{r.displayName}</Typography.Link>
                  ) : (
                    r.displayName
                  )
                }
                extra={<Tag>{GENDER_LABEL[r.gender]}</Tag>}
              >
                <div style={{ fontSize: 12, marginBottom: 6 }}>
                  {r.roomTypeCode}
                  {r.status === 'INACTIVE' && ' · ngừng hoạt động'}
                </div>
                <Flex wrap gap={4}>
                  {r.beds.map((b) => (
                    <Tooltip key={b.id} title={`${BED_STATUS[b.status].label}${b.note ? ': ' + b.note : ''}`}>
                      <Tag
                        color={BED_STATUS[b.status].color}
                        style={{ cursor: canEdit ? 'pointer' : 'default', margin: 0 }}
                        onClick={() => canEdit && setBed(b)}
                      >
                        {b.label}
                      </Tag>
                    </Tooltip>
                  ))}
                </Flex>
              </Card>
            ))}
          </Flex>
        </div>
      ))}
      <RoomFormModal room={room} onClose={() => setRoom(null)} />
      <BedModal bed={bed} onClose={() => setBed(null)} />
    </>
  )
}

function BedModal({ bed, onClose }: { bed: Bed | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  useEffect(() => {
    if (bed) form.setFieldsValue({ status: bed.status, note: bed.note ?? '' })
  }, [bed, form])
  const save = useMutation({
    mutationFn: (v: object) => api(`/admin/beds/${bed?.id}`, json('PATCH', v)),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['floor-plan'] })
      qc.invalidateQueries({ queryKey: ['rooms'] })
      onClose()
    },
    onError,
  })
  return (
    <Modal title={`Giường ${bed?.label ?? ''}`} open={bed !== null} onCancel={onClose} onOk={() => form.submit()} confirmLoading={save.isPending} okText="Lưu" forceRender>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Form.Item name="status" label="Trạng thái" rules={[{ required: true }]}>
          <Select options={bedStatusOptions} />
        </Form.Item>
        <Form.Item name="note" label="Ghi chú">
          <Input.TextArea rows={2} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
