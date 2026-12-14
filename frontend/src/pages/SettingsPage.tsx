import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Input, InputNumber, Space } from 'antd'
import { useEffect } from 'react'
import { api, ApiErrorResponse } from '../api/client'
import { json, type Setting } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { PageHeader } from '../components/ui/PageHeader'
import { formatVnd, moneyInput } from '../lib/format'
import { SETTING_LABELS } from '../lib/settingLabels'
import { useApiError } from '../lib/useApiError'

const GROUPS: { key: Setting['group']; title: string }[] = [
  { key: 'FINANCE', title: 'Tài chính' },
  { key: 'REGISTRATION', title: 'Đăng ký' },
  { key: 'MATCHING', title: 'Ghép phòng' },
  { key: 'STUDENTS', title: 'Sinh viên' },
  { key: 'SELF_SERVICE', title: 'Tự phục vụ' },
]

export function SettingsPage() {
  const canEdit = useHasRole('DORM_MANAGER', 'ACCOUNTANT')
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message, notification } = App.useApp()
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
    // dòng 6: each problem sits under its own field, named by its label; keys with no field (the weight total) go in the notice.
    onError: (err) => {
      if (!(err instanceof ApiErrorResponse) || !err.details) return onError(err)
      const fields = new Set(data?.map((s) => s.key))
      const problems = Object.entries(err.details).map(([key, text]) => ({ key, text: String(text) }))
      form.setFields(problems.filter((p) => fields.has(p.key)).map((p) => ({ name: p.key, errors: [p.text] })))
      const other = problems.filter((p) => !fields.has(p.key))
      notification.error({
        title: err.message,
        description: other.length > 0
          ? <ul style={{ margin: 0, paddingLeft: 18 }}>{other.map((p) => <li key={p.key}>{SETTING_LABELS[p.key] ? `${SETTING_LABELS[p.key]}: ${p.text}` : p.text}</li>)}</ul>
          : 'Xem lỗi ngay dưới từng ô.',
      })
    },
  })

  return (
    <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} disabled={!canEdit}>
      <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
        <PageHeader title="Cấu hình" />
        {GROUPS.map((g) => (
          <Card key={g.key} title={g.title}>
            {data
              ?.filter((s) => s.group === g.key)
              .map((s) => (
                <Form.Item
                  key={s.key}
                  name={s.key}
                  label={SETTING_LABELS[s.key] ?? s.key}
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
