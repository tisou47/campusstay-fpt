import { useQuery } from '@tanstack/react-query'
import { Alert, Button, Card, Flex, Skeleton, Space, Typography } from 'antd'
import { useNavigate } from 'react-router-dom'
import { api } from '../../api/client'
import type { Invoice, MyStay, Registration, Student, SurveyView } from '../../api/types'
import { CreditCard } from '../../components/CreditCard'
import { PageHeader } from '../../components/ui/PageHeader'
import { QueryState } from '../../components/ui/QueryState'
import { fmtDateTime } from './format'
import { nextStep } from './nextStep'

export function StudentHomePage() {
  const navigate = useNavigate()
  const profile = useQuery({ queryKey: ['me', 'profile'], queryFn: () => api<Student>('/me/profile') })
  const survey = useQuery({ queryKey: ['me', 'survey'], queryFn: () => api<SurveyView>('/me/survey') })
  // Same keys as the registration and invoice pages, so the three never disagree.
  const reg = useQuery({ queryKey: ['me', 'registration'], queryFn: () => api<Registration>('/me/registration') })
  const invoices = useQuery({ queryKey: ['me', 'invoices'], queryFn: () => api<Invoice[]>('/me/invoices') })
  const stays = useQuery({ queryKey: ['me', 'stays'], queryFn: () => api<MyStay[]>('/me/stays') })

  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      {profile.isError && !profile.data && <PageHeader title="Trang chủ" />}
      <QueryState query={profile} errorText="Không tải được hồ sơ."
        skeleton={<Skeleton active title={{ width: '60%' }} paragraph={{ rows: 1, width: '30%' }} />}>
        {(p) => (
          <div>
            <PageHeader title={`Xin chào, ${p.fullName}`} />
            <Typography.Text type="secondary">MSSV {p.studentCode}</Typography.Text>
          </div>
        )}
      </QueryState>
      <Card title="Việc tiếp theo">
        <QueryState query={reg} errorText="Không tải được việc tiếp theo.">
          {(r) => (
            <QueryState query={invoices} errorText="Không tải được việc tiếp theo.">
              {(list) => (
                <QueryState query={stays} errorText="Không tải được việc tiếp theo.">
                  {(bookings) => {
                    const step = nextStep(r, list, bookings, r.surveyDone)
                    if (!step) return <Typography.Text type="secondary">Hiện bạn không có việc gì cần làm.</Typography.Text>
                    return (
                      <Flex vertical gap={12}>
                        <Typography.Text strong style={{ fontSize: 17 }}>{step.title}</Typography.Text>
                        <Button type="primary" block onClick={() => navigate(step.to)}>{step.action}</Button>
                      </Flex>
                    )
                  }}
                </QueryState>
              )}
            </QueryState>
          )}
        </QueryState>
      </Card>
      <CreditCard path="/me/credit" />
      <Card title="Khảo sát thói quen sinh hoạt">
        <QueryState query={survey} errorText="Không tải được khảo sát.">
          {(s) => (
            <>
              {!s.updatedAt && (
                <Alert type="warning" showIcon title="Bạn chưa làm khảo sát. Kết quả dùng để ghép bạn cùng phòng hợp với bạn." />
              )}
              {s.updatedAt && s.missing.length > 0 && (
                <Alert type="info" showIcon title={`Có câu hỏi mới (${s.missing.length} câu). Hãy trả lời thêm.`} />
              )}
              {s.updatedAt && s.missing.length === 0 && (
                <Alert type="success" showIcon title={`Đã làm khảo sát, cập nhật lúc ${fmtDateTime(s.updatedAt)}. Bạn có thể sửa bất cứ lúc nào.`} />
              )}
              <Button block style={{ marginTop: 16 }} onClick={() => navigate('/student/survey')}>
                {s.updatedAt ? 'Xem / sửa khảo sát' : 'Làm khảo sát'}
              </Button>
            </>
          )}
        </QueryState>
      </Card>
    </Space>
  )
}
