import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button, Form, Input, InputNumber, Modal, Popconfirm, Space, Switch, Typography } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { StatusTag } from '../components/ui/StatusTag'
import { useState } from 'react'
import { api } from '../api/client'
import { json, type SurveyQuestion } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { reorder } from '../lib/reorder'
import { useApiError } from '../lib/useApiError'

export function SurveyQuestionsPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const qc = useQueryClient()
  const onError = useApiError()
  const [editing, setEditing] = useState<Partial<SurveyQuestion> | null>(null)
  const [dragFrom, setDragFrom] = useState<number | null>(null)
  const [form] = Form.useForm()
  const { data, isLoading } = useQuery({
    queryKey: ['survey-questions'],
    queryFn: () => api<SurveyQuestion[]>('/admin/survey-questions'),
  })
  const refresh = () => qc.invalidateQueries({ queryKey: ['survey-questions'] })

  const save = useMutation({
    mutationFn: (values: Partial<SurveyQuestion>) =>
      editing?.id
        ? api(`/admin/survey-questions/${editing.id}`, json('PUT', { ...editing, ...values }))
        : api('/admin/survey-questions', json('POST', values)),
    onSuccess: () => {
      setEditing(null)
      refresh()
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: (id: number) => api(`/admin/survey-questions/${id}`, { method: 'DELETE' }),
    onSuccess: refresh,
    onError,
  })
  // Renumber 10, 20, 30... and save only the questions whose position changed.
  const move = useMutation({
    mutationFn: async ({ from, to }: { from: number; to: number }) => {
      const moved = reorder(data!, from, to)
      for (const [i, q] of moved.entries()) {
        if (q.sortOrder !== (i + 1) * 10)
          await api(`/admin/survey-questions/${q.id}`, json('PUT', { ...q, sortOrder: (i + 1) * 10 }))
      }
    },
    onSettled: refresh,
    onError,
  })

  function open(q: Partial<SurveyQuestion>) {
    setEditing(q)
    form.setFieldsValue({ code: '', text: '', lowLabel: '', highLabel: '', weight: 1, active: true, ...q })
  }

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Câu hỏi khảo sát thói quen" extra={canEdit && <Button type="primary" onClick={() => open({})}>Thêm câu hỏi</Button>} />
      <Typography.Paragraph type="secondary">
        Mọi câu là thang 1–5. Trọng số (1–5) quyết định câu đó nặng bao nhiêu khi ghép phòng.
        {canEdit && ' Kéo một dòng để đổi thứ tự hiển thị.'} Câu đã có người trả lời không xóa được — hãy vô hiệu hóa để ẩn khỏi khảo sát.
      </Typography.Paragraph>
      <DataTable
        rowKey="id"
        loading={isLoading || move.isPending}
        dataSource={data}
        pagination={false}
        onRow={(_, index) =>
          canEdit
            ? {
                draggable: true,
                style: { cursor: 'grab' },
                onDragStart: () => setDragFrom(index ?? null),
                onDragOver: (e) => e.preventDefault(),
                onDrop: () => {
                  if (dragFrom !== null && index !== undefined && dragFrom !== index) move.mutate({ from: dragFrom, to: index })
                  setDragFrom(null)
                },
              }
            : {}
        }
        columns={[
          { title: 'Mã', dataIndex: 'code' },
          { title: 'Câu hỏi', dataIndex: 'text' },
          { title: '1 =', dataIndex: 'lowLabel' },
          { title: '5 =', dataIndex: 'highLabel' },
          { title: 'Trọng số', dataIndex: 'weight' },
          { title: 'Trạng thái', dataIndex: 'active', render: (a: boolean) => (a ? <StatusTag tone="success">Đang dùng</StatusTag> : <StatusTag tone="neutral">Vô hiệu hóa</StatusTag>) },
          ...(canEdit
            ? [{
                title: '',
                key: 'actions',
                render: (_: unknown, q: SurveyQuestion) => (
                  <Space>
                    <Button size="small" onClick={() => open(q)}>Sửa</Button>
                    <Popconfirm title={`Xóa câu ${q.code}?`} onConfirm={() => remove.mutate(q.id)}>
                      <Button size="small" danger>Xóa</Button>
                    </Popconfirm>
                  </Space>
                ),
              }]
            : []),
        ]}
      />
      <Modal
        title={editing?.id ? 'Sửa câu hỏi' : 'Thêm câu hỏi'}
        open={editing !== null}
        onCancel={() => setEditing(null)}
        onOk={() => form.submit()}
        confirmLoading={save.isPending}
        okText="Lưu"
        forceRender
      >
        <Form form={form} layout="vertical" onFinish={(v) => save.mutate(v)}>
          <Form.Item name="code" label="Mã" normalize={(v: string) => v?.toUpperCase()}
            rules={[{ required: true }, { pattern: /^[A-Z0-9_]{1,30}$/, message: 'Chỉ gồm chữ HOA không dấu, số và _' }]}
            extra={editing?.id ? 'Câu trả lời lưu theo mã nên mã không sửa được.' : 'Ví dụ SLEEP_TIME. Không sửa được sau khi tạo.'}>
            <Input disabled={!!editing?.id} />
          </Form.Item>
          <Form.Item name="text" label="Câu hỏi" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Space wrap>
            <Form.Item name="lowLabel" label="Nhãn mức 1" rules={[{ required: true }]}>
              <Input placeholder="Trước 22h" />
            </Form.Item>
            <Form.Item name="highLabel" label="Nhãn mức 5" rules={[{ required: true }]}>
              <Input placeholder="Sau 1h sáng" />
            </Form.Item>
          </Space>
          <Space wrap>
            <Form.Item name="weight" label="Trọng số" rules={[{ required: true }]}>
              <InputNumber min={1} max={5} precision={0} />
            </Form.Item>
            <Form.Item name="active" label="Đang dùng" valuePropName="checked">
              <Switch />
            </Form.Item>
          </Space>
        </Form>
      </Modal>
    </Space>
  )
}
