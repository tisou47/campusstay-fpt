import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Radio, Typography } from 'antd'
import { useEffect } from 'react'
import { api } from '../../api/client'
import { json, type SurveyView } from '../../api/types'
import { useApiError } from '../../lib/useApiError'

// Buttons, not a Slider: an untouched Slider shows its handle at 1, so clicking 1 changed nothing.
const LEVELS = [1, 2, 3, 4, 5].map((v) => ({ value: v, label: String(v) }))

export function SurveyPage() {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const { data, isLoading } = useQuery({ queryKey: ['me', 'survey'], queryFn: () => api<SurveyView>('/me/survey') })
  useEffect(() => {
    if (data?.answers) form.setFieldsValue(data.answers)
  }, [data, form])

  const save = useMutation({
    mutationFn: (answers: Record<string, number>) => api<SurveyView>('/me/survey', json('PUT', { answers })),
    onSuccess: (fresh) => {
      qc.setQueryData(['me', 'survey'], fresh)
      message.success('Đã lưu câu trả lời')
    },
    onError,
  })

  return (
    <Card title="Khảo sát thói quen sinh hoạt" loading={isLoading}>
      <Typography.Paragraph type="secondary">
        Chọn một mức từ 1 đến 5 cho mỗi câu. Trả lời thật lòng giúp KTX xếp bạn ở cùng người hợp thói quen.
      </Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} requiredMark={false}>
        {data?.questions.map((q, i) => (
          <Form.Item
            key={q.code}
            name={q.code}
            label={`${i + 1}. ${q.text}${data.missing.includes(q.code) && data.updatedAt ? ' (câu mới)' : ''}`}
            rules={[{ required: true, message: 'Hãy chọn một mức' }]}
            extra={
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: 16 }}>
                <span>1 = {q.lowLabel}</span>
                <span style={{ textAlign: 'right' }}>5 = {q.highLabel}</span>
              </div>
            }
          >
            <Radio.Group options={LEVELS} optionType="button" buttonStyle="solid" />
          </Form.Item>
        ))}
        <Button type="primary" htmlType="submit" loading={save.isPending} block>
          Lưu câu trả lời
        </Button>
      </Form>
    </Card>
  )
}
