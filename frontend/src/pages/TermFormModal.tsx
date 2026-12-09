import { useMutation, useQueryClient } from '@tanstack/react-query'
import { DatePicker, Form, Input, InputNumber, Modal, Select, Space } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useEffect } from 'react'
import { api } from '../api/client'
import { json, type Term } from '../api/types'
import { SEASONS, termName, type Season } from '../lib/format'
import { useApiError } from '../lib/useApiError'

const MILESTONES = [
  ['renewalOpenAt', 'Mở gia hạn'],
  ['renewalCloseAt', 'Đóng gia hạn'],
  ['registrationOpenAt', 'Mở đăng ký mới'],
  ['registrationCloseAt', 'Đóng đăng ký mới'],
] as const

/** Create (term = {}) or edit a term. Season and year are fixed once created. */
export function TermFormModal({ term, onClose }: { term: Partial<Term> | null; onClose: () => void }) {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const season: Season | undefined = Form.useWatch('season', form)
  const year: number | undefined = Form.useWatch('year', form)

  useEffect(() => {
    if (!term) return
    const values: Record<string, unknown> = { season: 'FALL', year: dayjs().year(), ...term }
    for (const k of ['startDate', 'endDate', ...MILESTONES.map((m) => m[0])] as const) {
      const v = term[k as keyof Term]
      values[k] = v ? dayjs(v as string) : undefined
    }
    form.resetFields()
    form.setFieldsValue(values)
  }, [term, form])

  const save = useMutation({
    mutationFn: (v: Record<string, unknown>) => {
      const body: Record<string, unknown> = { ...v }
      body.startDate = (v.startDate as Dayjs).format('YYYY-MM-DD')
      body.endDate = (v.endDate as Dayjs).format('YYYY-MM-DD')
      for (const [k] of MILESTONES) body[k] = v[k] ? (v[k] as Dayjs).toISOString() : null
      return term?.id ? api(`/admin/terms/${term.id}`, json('PUT', body)) : api('/admin/terms', json('POST', body))
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['terms'] })
      onClose()
    },
    onError,
  })

  return (
    <Modal
      title={term?.id ? `Sửa kỳ ${term.name}` : 'Thêm kỳ học'}
      open={term !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      confirmLoading={save.isPending}
      okText="Lưu"
      width={640}
      forceRender
    >
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
        <Space wrap>
          <Form.Item name="season" label="Mùa" rules={[{ required: true }]}>
            <Select style={{ width: 140 }} options={SEASONS} disabled={!!term?.id} />
          </Form.Item>
          <Form.Item name="year" label="Năm" rules={[{ required: true }]}>
            <InputNumber min={2020} max={2100} disabled={!!term?.id} />
          </Form.Item>
          <Form.Item name="name" label="Tên hiển thị" extra="Để trống sẽ dùng tên mặc định">
            <Input placeholder={season && year ? termName(season, year) : ''} />
          </Form.Item>
        </Space>
        <Space wrap>
          <Form.Item name="startDate" label="Ngày bắt đầu kỳ" rules={[{ required: true }]}>
            <DatePicker format="DD/MM/YYYY" />
          </Form.Item>
          <Form.Item name="endDate" label="Ngày kết thúc kỳ" rules={[{ required: true }]}>
            <DatePicker format="DD/MM/YYYY" />
          </Form.Item>
        </Space>
        <div style={{ marginBottom: 8 }}>
          Các mốc (được để trống khi còn nháp, phải đủ trước khi mở kỳ): mở gia hạn &lt; đóng gia hạn ≤ mở đăng ký &lt; đóng đăng ký ≤ ngày bắt đầu kỳ.
        </div>
        <Space wrap>
          {MILESTONES.map(([name, label]) => (
            <Form.Item key={name} name={name} label={label}>
              <DatePicker showTime format="DD/MM/YYYY HH:mm" />
            </Form.Item>
          ))}
        </Space>
      </Form>
    </Modal>
  )
}
