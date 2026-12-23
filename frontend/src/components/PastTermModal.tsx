import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Form, Input, InputNumber, Modal, Select, Space, Typography } from 'antd'
import { useEffect } from 'react'
import { api } from '../api/client'
import { GENDER_LABEL, json, type Gender, type PastTermRoom, type PastTermView, type RoomType } from '../api/types'
import { SEASONS, type Season } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { DataTable } from './ui/DataTable'

type Row = { roomTypeId: number; roomTypeName: string; gender: Gender }
type Numbers = { beds?: number | null; residents?: number | null; renewals?: number | null }
type Values = { season: Season; year: number; latePercent?: number | null; source: string; cells?: Record<string, Numbers> }

const key = (r: Row) => `${r.roomTypeId}_${r.gender}`
const COLUMNS = [['beds', 'Số giường'], ['residents', 'Người đã ở'], ['renewals', 'Trong đó gia hạn']] as const

/** Totals of a term from before CampusStay. `term`: null adds one, undefined keeps the box closed. */
export function PastTermModal({ term, onClose }: { term: PastTermView | null | undefined; onClose: () => void }) {
  const [form] = Form.useForm<Values>()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const open = term !== undefined
  const types = useQuery({ queryKey: ['room-types'], queryFn: () => api<RoomType[]>('/admin/room-types'), enabled: open })

  useEffect(() => {
    if (!open) return
    form.resetFields()
    if (term) {
      form.setFieldsValue({
        season: term.season, year: term.year, latePercent: term.latePercent, source: term.source,
        cells: Object.fromEntries(term.rooms.map((r) => [key(r), { beds: r.beds, residents: r.residents, renewals: r.renewals }])),
      })
    }
  }, [open, term, form])

  const save = useMutation({
    mutationFn: (v: Values) => {
      const rooms = rows.flatMap((r) => {
        const n = v.cells?.[key(r)]
        if (n?.beds == null && n?.residents == null && n?.renewals == null) return []
        return [{ roomTypeId: r.roomTypeId, gender: r.gender, beds: n.beds ?? 0, residents: n.residents ?? 0, renewals: n.renewals ?? null }]
      })
      return api<PastTermView>(term ? `/admin/past-terms/${term.id}` : '/admin/past-terms',
        json(term ? 'PUT' : 'POST', { season: v.season, year: v.year, latePercent: v.latePercent ?? null, source: v.source, rooms }))
    },
    onSuccess: () => {
      message.success('Đã lưu số liệu kỳ cũ')
      qc.invalidateQueries({ queryKey: ['forecast'] })
      onClose()
    },
    onError,
  })

  // A room type no longer in use still has its line when the saved term has figures for it.
  const rows: Row[] = (types.data ?? []).filter((t) => t.active)
    .flatMap((t) => (['MALE', 'FEMALE'] as const).map((gender) => ({ roomTypeId: t.id, roomTypeName: t.name, gender })))
  term?.rooms.forEach((r: PastTermRoom) => {
    if (!rows.some((x) => key(x) === key(r))) rows.push({ roomTypeId: r.roomTypeId, roomTypeName: r.roomTypeName, gender: r.gender })
  })

  return (
    <Modal title={term ? `Sửa ${term.name}` : 'Thêm kỳ cũ'} open={open} onCancel={onClose} onOk={() => form.submit()} width={760}
      okText="Lưu" cancelText="Hủy" confirmLoading={save.isPending} okButtonProps={{ disabled: !types.isSuccess }} forceRender>
      <Form form={form} name="past-term" layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Typography.Paragraph type="secondary">
          Nhập số tổng hợp của một kỳ trước khi dùng CampusStay. Ô gia hạn để trống nghĩa là không rõ.
        </Typography.Paragraph>
        <Space wrap align="start">
          <Form.Item name="season" label="Mùa" rules={[{ required: true, message: 'Chọn mùa' }]}>
            <Select options={SEASONS} style={{ width: 120 }} />
          </Form.Item>
          <Form.Item name="year" label="Năm" rules={[{ required: true, message: 'Nhập năm' }]}>
            <InputNumber min={2000} max={2100} precision={0} />
          </Form.Item>
          <Form.Item name="latePercent" label="Trả chậm điện nước (%)">
            <InputNumber min={0} max={100} step={0.1} precision={1} decimalSeparator="," placeholder="Không rõ" />
          </Form.Item>
        </Space>
        <Form.Item name="source" label="Nguồn số liệu" rules={[{ required: true, whitespace: true, message: 'Ghi nguồn số liệu' }]}>
          <Input maxLength={200} placeholder="Ví dụ: báo cáo cuối kỳ của KTX" />
        </Form.Item>
        <DataTable<Row> rowKey={key} size="small" pagination={false} loading={types.isLoading} dataSource={rows}
          columns={[
            { title: 'Loại phòng', render: (_, r) => `${r.roomTypeName} · ${GENDER_LABEL[r.gender]}` },
            ...COLUMNS.map(([field, title]) => ({
              title,
              render: (_: unknown, r: Row) => (
                <Form.Item name={['cells', key(r), field]} noStyle>
                  <InputNumber min={0} precision={0} style={{ width: 100 }} aria-label={`${title}, ${r.roomTypeName} ${GENDER_LABEL[r.gender]}`} />
                </Form.Item>
              ),
            })),
          ]} />
      </Form>
    </Modal>
  )
}
