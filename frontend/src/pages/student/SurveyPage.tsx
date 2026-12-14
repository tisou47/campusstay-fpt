import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Card, Form, Radio, Space, Typography } from 'antd'
import { useEffect } from 'react'
import { api } from '../../api/client'
import { json, type SurveyView } from '../../api/types'
import { PageHeader } from '../../components/ui/PageHeader'
import { QueryState } from '../../components/ui/QueryState'
import { useApiError } from '../../lib/useApiError'

// Buttons, not a Slider: an untouched Slider shows its handle at 1, so clicking 1 changed nothing.
const LEVELS = [1, 2, 3, 4, 5].map((v) => ({ value: v, label: String(v) }))

export function SurveyPage() {
  const [form] = Form.useForm()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const query = useQuery({ queryKey: ['me', 'survey'], queryFn: () => api<SurveyView>('/me/survey') })
  const data = query.data
  useEffect(() => {
    if (data?.answers) form.setFieldsValue(data.answers)
  }, [data, form])

  const save = useMutation({
    mutationFn: (answers: Record<string, number>) => api<SurveyView>('/me/survey', json('PUT', { answers })),
    onSuccess: (fresh) => {
      qc.setQueryData(['me', 'survey'], fresh)
      qc.invalidateQueries({ queryKey: ['me', 'registration'] }) // surveyDone, read by the home page's next step
      message.success('Đã lưu câu trả lời')
    },
    onError,
  })

  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      <PageHeader title="Khảo sát thói quen sinh hoạt" />
      <Card>
        <QueryState query={query} errorText="Không tải được khảo sát." isEmpty={(d) => d.questions.length === 0}
          empty="Ban quản lý chưa đặt câu hỏi khảo sát nào.">
          {(survey) => (
            <>
              <Typography.Paragraph type="secondary">
                Chọn một mức từ 1 đến 5 cho mỗi câu. Trả lời thật lòng giúp KTX xếp bạn ở cùng người hợp thói quen.
              </Typography.Paragraph>
              <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)} requiredMark={false}>
                {survey.questions.map((q, i) => (
                  <Form.Item
                    key={q.code}
                    name={q.code}
                    label={`${i + 1}. ${q.text}${survey.missing.includes(q.code) && survey.updatedAt ? ' (câu mới)' : ''}`}
                    rules={[{ required: true, message: 'Hãy chọn một mức' }]}
                    extra={
                      <div style={{ display: 'flex', justifyContent: 'space-between', gap: 16 }}>
                        <span>1 = {q.lowLabel}</span>
                        <span style={{ textAlign: 'right' }}>5 = {q.highLabel}</span>
                      </div>
                    }
                  >
                    {/* Five equal buttons across the row: each a thumb-sized target on a phone (lát 29). */}
                    <Radio.Group options={LEVELS} optionType="button" buttonStyle="solid" block />
                  </Form.Item>
                ))}
                <Button type="primary" htmlType="submit" loading={save.isPending} block>
                  Lưu câu trả lời
                </Button>
              </Form>
            </>
          )}
        </QueryState>
      </Card>
    </Space>
  )
}
