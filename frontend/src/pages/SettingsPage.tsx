import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Input, InputNumber, Space } from 'antd'
import { useEffect } from 'react'
import { api } from '../api/client'
import { json, type Setting } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { formatVnd, moneyInput } from '../lib/format'
import { useApiError } from '../lib/useApiError'

const GROUPS: { key: Setting['group']; title: string }[] = [
  { key: 'FINANCE', title: 'Tài chính' },
  { key: 'REGISTRATION', title: 'Đăng ký' },
  { key: 'MATCHING', title: 'Ghép phòng' },
  { key: 'STUDENTS', title: 'Sinh viên' },
  { key: 'SELF_SERVICE', title: 'Tự phục vụ' },
]

const LABELS: Record<string, string> = {
  DEPOSIT_AMOUNT: 'Tiền cọc',
  ELEC_PRICE_PER_KWH: 'Đơn giá điện (mỗi kWh)',
  WATER_PRICE_PER_M3: 'Đơn giá nước (mỗi m³)',
  HOLD_HOURS: 'Thời gian giữ chỗ (giờ)',
  NO_SHOW_DAYS: 'Hạn nhận phòng (ngày)',
  MATCH_WEIGHT_LIFESTYLE: 'Trọng số thói quen sinh hoạt (%)',
  MATCH_WEIGHT_COHORT: 'Trọng số cùng khóa (%)',
  MATCH_WEIGHT_MAJOR: 'Trọng số cùng ngành (%)',
  STUDENT_CODE_PATTERN: 'Định dạng MSSV (biểu thức chính quy)',
}

export function SettingsPage() {
  const canEdit = useHasRole('DORM_MANAGER', 'ACCOUNTANT')
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const { data } = useQuery({ queryKey: ['settings'], queryFn: () => api<Setting[]>('/admin/settings') })
  useEffect(() => {
    if (data) form.setFieldsValue(Object.fromEntries(data.map((s) => [s.key, s.value])))
  }, [data, form])

  const save = useMutation({
    mutationFn: (values: Record<string, number | string>) => api<Setting[]>('/admin/settings', json('PUT', values)),
    onSuccess: (fresh) => {
      qc.setQueryData(['settings'], fresh)
      message.success('Đã lưu cấu hình')
    },
    onError,
  })

  return (
    <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} disabled={!canEdit}>
      <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
        {GROUPS.map((g) => (
          <Card key={g.key} title={g.title}>
            {data
              ?.filter((s) => s.group === g.key)
              .map((s) => (
                <Form.Item
                  key={s.key}
                  name={s.key}
                  label={LABELS[s.key] ?? s.key}
                  extra={limits(s)}
                  rules={[{ required: true }]}
                >
                  {s.type === 'TEXT' ? (
                    <Input style={{ maxWidth: 360, fontFamily: 'monospace' }} />
                  ) : s.type === 'MONEY' ? (
                    <InputNumber min={0} style={{ width: 240 }} suffix="₫" {...moneyInput} />
                  ) : (
                    <InputNumber min={s.min ?? undefined} max={s.max ?? undefined} precision={s.type === 'DECIMAL' ? 2 : 0} style={{ width: 240 }} />
                  )}
                </Form.Item>
              ))}
          </Card>
        ))}
        {canEdit && (
          <Button type="primary" htmlType="submit" loading={save.isPending}>
            Lưu cấu hình
          </Button>
        )}
      </Space>
    </Form>
  )
}

function limits(s: Setting): string {
  if (s.type === 'TEXT' || s.min === null || s.max === null) return s.description
  const range = s.type === 'MONEY' ? formatVnd(s.min) + ' – ' + formatVnd(s.max) : s.min + ' – ' + s.max
  return `${s.description} Giới hạn: ${range}.`
}
