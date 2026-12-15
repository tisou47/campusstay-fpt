import { useMutation } from '@tanstack/react-query'
import { Button, Space, Typography } from 'antd'
import { api } from '../api/client'
import type { RoomExplanationView } from '../api/types'
import { StatusTag } from './ui/StatusTag'

type Props = {
  batchId: number
  roomId: number
  /** How many people in the room answered the survey. */
  surveyed: number
  name: (studentId: number) => string
}

/** Why the people of one previewed room fit, in AI's words (slice 32). Only to read: nothing here changes the allocation. */
export function RoomExplanation({ batchId, roomId, surveyed, name }: Props) {
  // No error toast: without an answer the allocation still works, so a quiet line and "Thử lại" are enough.
  const ask = useMutation({
    mutationFn: () => api<RoomExplanationView>(`/admin/allocation-batches/${batchId}/rooms/${roomId}/explanation`, { method: 'POST' }),
  })
  const answer = ask.data?.explanation
  const failed = ask.isError || (ask.isSuccess && !answer)
  return (
    <div aria-live="polite" style={{ marginTop: 16 }}>
      {failed && <Typography.Paragraph type="secondary">Chưa có giải thích của AI</Typography.Paragraph>}
      {!answer && (
        <Button disabled={surveyed < 2} loading={ask.isPending} onClick={() => ask.mutate()}>
          {failed ? 'Thử lại' : 'Giải thích bằng AI'}
        </Button>
      )}
      {surveyed < 2 && (
        <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>
          Cần ít nhất 2 người trong phòng đã làm khảo sát
        </Typography.Paragraph>
      )}
      {answer && (
        <>
          <Space align="baseline">
            <Typography.Title level={5}>Giải thích của AI</Typography.Title>
            <StatusTag tone="info">AI viết</StatusTag>
          </Space>
          <Typography.Paragraph type="secondary">
            {ask.data?.studentIds.map((id, i) => `Bạn ${i + 1}: ${name(id)}`).join(' · ')}
          </Typography.Paragraph>
          <Typography.Paragraph>{answer.tomTat}</Typography.Paragraph>
          <Points title="Hợp nhau" points={answer.diemHop} />
          <Points title="Cần lưu ý" points={answer.canLuuY} />
          <Typography.Paragraph type="secondary">Do AI viết, chỉ để tham khảo, không quyết định việc xếp phòng.</Typography.Paragraph>
        </>
      )}
    </div>
  )
}

function Points({ title, points }: { title: string; points: string[] }) {
  if (points.length === 0) return null
  return (
    <>
      <Typography.Text strong>{title}</Typography.Text>
      <ul style={{ margin: '4px 0 12px', paddingInlineStart: 20 }}>
        {points.map((p, i) => <li key={i}>{p}</li>)}
      </ul>
    </>
  )
}
