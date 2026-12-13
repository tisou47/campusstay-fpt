import { useQuery } from '@tanstack/react-query'
import { Alert, Button, Card, Space, Typography } from 'antd'
import { useNavigate } from 'react-router-dom'
import { api } from '../../api/client'
import type { Student, SurveyView } from '../../api/types'
import { CreditCard } from '../../components/CreditCard'
import { fmtDateTime } from './format'

export function StudentHomePage() {
  const navigate = useNavigate()
  const profile = useQuery({ queryKey: ['me', 'profile'], queryFn: () => api<Student>('/me/profile') })
  const survey = useQuery({ queryKey: ['me', 'survey'], queryFn: () => api<SurveyView>('/me/survey') })
  const s = survey.data

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card loading={profile.isLoading}>
        <Typography.Title level={4} style={{ marginTop: 0 }}>
          Xin chào, {profile.data?.fullName}
        </Typography.Title>
        <Typography.Text type="secondary">MSSV {profile.data?.studentCode}</Typography.Text>
      </Card>
      <CreditCard path="/me/credit" />
      <Card title="Khảo sát thói quen sinh hoạt" loading={survey.isLoading}>
        {s && !s.updatedAt && (
          <Alert type="warning" showIcon title="Bạn chưa làm khảo sát. Kết quả dùng để ghép bạn cùng phòng hợp với bạn." />
        )}
        {s?.updatedAt && s.missing.length > 0 && (
          <Alert type="info" showIcon title={`Có câu hỏi mới (${s.missing.length} câu). Hãy trả lời thêm.`} />
        )}
        {s?.updatedAt && s.missing.length === 0 && (
          <Alert type="success" showIcon title={`Đã làm khảo sát, cập nhật lúc ${fmtDateTime(s.updatedAt)}. Bạn có thể sửa bất cứ lúc nào.`} />
        )}
        <Button type="primary" style={{ marginTop: 16 }} onClick={() => navigate('/student/survey')}>
          {s?.updatedAt ? 'Xem / sửa khảo sát' : 'Làm khảo sát'}
        </Button>
      </Card>
    </Space>
  )
}
