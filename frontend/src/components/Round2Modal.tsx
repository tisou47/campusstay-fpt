import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, DatePicker, Descriptions, Form, Modal, Popconfirm, Space, Typography } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { json, type Term, type TermPrice } from '../api/types'
import { formatVnd, priceFrom } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { fmtDate, fmtDateTime } from '../pages/TermsPage'
import { DataTable } from './ui/DataTable'

/** "Đăng ký đợt 2" on a term: its three marks, and for a manager set, edit, clear. Not shown on a draft term. */
export function Round2Card({ term, canEdit }: { term: Term; canEdit: boolean }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [editing, setEditing] = useState(false)
  const settable = term.status === 'OPEN' || term.status === 'ACTIVE'
  const clear = useMutation({
    mutationFn: () => api<Term>(`/admin/terms/${term.id}/round2`, { method: 'DELETE' }),
    onSuccess: () => {
      message.success('Đã bỏ đợt 2')
      qc.invalidateQueries({ queryKey: ['terms'] })
    },
    onError,
  })
  if (!settable && !term.round2MoveInOn) return null

  return (
    <Card title="Đăng ký đợt 2" size="small" style={{ marginTop: 16 }}
      extra={canEdit && settable && (
        <Space wrap>
          {term.round2MoveInOn ? (
            <>
              <Button onClick={() => setEditing(true)}>Sửa</Button>
              <Popconfirm title="Bỏ đợt 2 của kỳ này?" onConfirm={() => clear.mutate()}>
                <Button danger loading={clear.isPending}>Bỏ đợt 2</Button>
              </Popconfirm>
            </>
          ) : (
            <Button type="primary" onClick={() => setEditing(true)}>Đặt đợt 2</Button>
          )}
        </Space>
      )}>
      {term.round2MoveInOn ? (
        <Descriptions column={{ xs: 1, md: 3 }} size="small">
          <Descriptions.Item label="Mở">{fmtDateTime(term.round2OpenAt)}</Descriptions.Item>
          <Descriptions.Item label="Đóng">{fmtDateTime(term.round2CloseAt)}</Descriptions.Item>
          <Descriptions.Item label="Ngày vào ở">{fmtDate(term.round2MoveInOn)}</Descriptions.Item>
        </Descriptions>
      ) : (
        <Typography.Text type="secondary">Chưa đặt đợt 2. Đợt 2 lấp giường trống, tiền phòng tính từ ngày vào ở.</Typography.Text>
      )}
      <Round2Modal term={editing ? term : null} onClose={() => setEditing(false)} />
    </Card>
  )
}

/** Set or change round 2. Picking the move-in day shows at once what each room type will cost. */
function Round2Modal({ term, onClose }: { term: Term | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const moveIn: Dayjs | undefined = Form.useWatch('moveInOn', form)
  const prices = useQuery({
    queryKey: ['terms', term?.id, 'prices'],
    queryFn: () => api<TermPrice[]>(`/admin/terms/${term!.id}/prices`),
    enabled: !!term,
  })

  useEffect(() => {
    if (!term) return
    form.resetFields()
    form.setFieldsValue({
      openAt: term.round2OpenAt ? dayjs(term.round2OpenAt) : undefined,
      closeAt: term.round2CloseAt ? dayjs(term.round2CloseAt) : undefined,
      moveInOn: term.round2MoveInOn ? dayjs(term.round2MoveInOn) : undefined,
    })
  }, [term, form])

  const save = useMutation({
    mutationFn: (v: { openAt: Dayjs; closeAt: Dayjs; moveInOn: Dayjs }) =>
      api<Term>(`/admin/terms/${term!.id}/round2`, json('PUT', {
        openAt: v.openAt.toISOString(), closeAt: v.closeAt.toISOString(), moveInOn: v.moveInOn.format('YYYY-MM-DD'),
      })),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['terms'] })
      onClose()
    },
    onError,
  })

  const moveInOn = moveIn?.format('YYYY-MM-DD') ?? null
  return (
    <Modal title={term?.round2MoveInOn ? 'Sửa đợt 2' : 'Đặt đợt 2'} open={term !== null} onCancel={onClose} onOk={() => form.submit()}
      confirmLoading={save.isPending} okText="Lưu" width={640} forceRender>
      <Form form={form} name="round2" layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Typography.Paragraph type="secondary">
          Đóng đăng ký đợt 1 ≤ mở &lt; đóng ≤ 00:00 ngày vào ở. Ngày vào ở trong kỳ. Đã có đơn đợt 2 thì chỉ đổi được giờ đóng.
        </Typography.Paragraph>
        <Space wrap>
          <Form.Item name="openAt" label="Mở" rules={[{ required: true }]}>
            <DatePicker showTime format="DD/MM/YYYY HH:mm" />
          </Form.Item>
          <Form.Item name="closeAt" label="Đóng" rules={[{ required: true }]}>
            <DatePicker showTime format="DD/MM/YYYY HH:mm" />
          </Form.Item>
          <Form.Item name="moveInOn" label="Ngày vào ở" rules={[{ required: true }]}>
            <DatePicker format="DD/MM/YYYY" />
          </Form.Item>
        </Space>
      </Form>
      {term && moveInOn && (
        <DataTable<TermPrice> rowKey="roomTypeId" size="small" pagination={false} loading={prices.isLoading}
          dataSource={prices.data?.filter((p) => p.price != null)}
          locale={{ emptyText: 'Kỳ này chưa có giá phòng.' }}
          columns={[
            { title: 'Loại phòng', dataIndex: 'roomTypeName' },
            { title: 'Giá cả kỳ', dataIndex: 'price', align: 'right', render: (p: number) => formatVnd(p) },
            {
              title: 'Giá từ ngày vào ở', key: 'from', align: 'right',
              render: (_: unknown, p) => formatVnd(priceFrom(p.price!, term.startDate, term.endDate, moveInOn)),
            },
          ]} />
      )}
    </Modal>
  )
}
