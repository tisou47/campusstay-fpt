import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Descriptions, Drawer, Form, Input, Modal, Select, Space, Timeline, Typography } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type AssetEvent, type Condition, type RoomAsset } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { ASSET_CONDITION, ASSET_SOURCE, assetConditionOptions, assetEventText } from '../lib/asset'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { QueryState } from './ui/QueryState'
import { StatusTag } from './ui/StatusTag'

/** One thing of a room: where it is, how it is, and everything that happened to it. */
export function AssetDrawer({ asset: a, onChange }: { asset: RoomAsset | null; onChange: (a: RoomAsset | null) => void }) {
  const canRemove = useHasRole('DORM_MANAGER')
  const [dialog, setDialog] = useState<'condition' | 'remove' | null>(null)
  const events = useQuery({
    queryKey: ['assets', 'events', a?.id],
    queryFn: () => api<AssetEvent[]>(`/admin/assets/${a!.id}/events`),
    enabled: a !== null,
  })
  return (
    <Drawer open={a !== null} onClose={() => onChange(null)} size="large" destroyOnHidden title={a && `${a.itemName} · ${a.code}`}>
      {a && (
        <Space orientation="vertical" size="large" style={{ width: '100%' }}>
          <Space wrap>
            <Button type="primary" onClick={() => setDialog('condition')}>Đổi tình trạng</Button>
            {canRemove && <Button danger onClick={() => setDialog('remove')}>Bỏ món</Button>}
          </Space>
          <Descriptions column={1} size="small" bordered items={[
            { key: 'condition', label: 'Tình trạng', children: <StatusTag tone={ASSET_CONDITION[a.condition].tone}>{ASSET_CONDITION[a.condition].label}</StatusTag> },
            { key: 'place', label: 'Vị trí', children: `${a.roomLabel} / ${a.bedLabel ?? 'Đồ chung'}` },
            { key: 'request', label: 'Phiếu đang mở', children: a.openRequestCode ?? 'Không có' },
          ]} />
          <div>
            <Typography.Title level={5}>Lịch sử</Typography.Title>
            <QueryState query={events} errorText="Không tải được lịch sử.">
              {(data) => (
                <Timeline items={data.map((e) => ({
                  children: (
                    <>
                      <Typography.Text strong>{assetEventText(e)}</Typography.Text>{' '}
                      <Typography.Text type="secondary">— {ASSET_SOURCE[e.source]}, {e.actorLabel}, {vnTime(e.at)}</Typography.Text>
                      {e.note && <div style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{e.note}</div>}
                    </>
                  ),
                }))} />
              )}
            </QueryState>
          </div>
          {/* key: a late answer must not close another thing opened since */}
          <ChangeModal key={a.id} asset={a} dialog={dialog} onClose={() => setDialog(null)} onDone={onChange} />
        </Space>
      )}
    </Drawer>
  )
}

function ChangeModal({ asset, dialog, onClose, onDone }: {
  asset: RoomAsset; dialog: 'condition' | 'remove' | null; onClose: () => void; onDone: (a: RoomAsset | null) => void
}) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const [form] = Form.useForm<{ condition?: Condition; reason: string }>()
  const removing = dialog === 'remove'
  const save = useMutation({
    mutationFn: (v: { condition?: Condition; reason: string }) =>
      api<RoomAsset | undefined>(`/admin/assets/${asset.id}/${dialog}`, json('POST', v)),
    onError,
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ['assets'] })
      qc.invalidateQueries({ queryKey: ['inspection-items'] })
    },
  })
  return (
    <Modal title={removing ? `Bỏ ${asset.itemName} khỏi phòng?` : 'Đổi tình trạng'} open={dialog !== null} cancelText="Đóng"
      okText={removing ? 'Bỏ khỏi phòng' : 'Lưu'} okButtonProps={{ danger: removing }} confirmLoading={save.isPending}
      onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      {removing && <Typography.Paragraph>Biên bản sau này không hỏi món này nữa. Lịch sử của món vẫn được giữ.</Typography.Paragraph>}
      <Form form={form} layout="vertical" preserve={false} initialValues={{ condition: asset.condition }}
        onFinish={(v) => save.mutate(v, {
          onSuccess: (updated) => {
            message.success(removing ? 'Đã bỏ món khỏi phòng' : 'Đã đổi tình trạng')
            onClose()
            onDone(updated ?? null)
          },
        })}>
        {!removing && (
          <Form.Item name="condition" label="Tình trạng mới"><Select aria-label="Tình trạng mới" options={assetConditionOptions} /></Form.Item>
        )}
        <Form.Item name="reason" label="Lý do"
          rules={[{ required: true, whitespace: true, min: 5, max: 500, transform: (v?: string) => v?.trim(), message: 'Lý do phải dài 5–500 ký tự' }]}>
          <Input.TextArea aria-label="Lý do" rows={3} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  )
}
