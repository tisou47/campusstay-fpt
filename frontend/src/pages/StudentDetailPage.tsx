import { useQuery } from '@tanstack/react-query'
import { Button, Card, Descriptions, Empty, Space, Table, Tag } from 'antd'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client'
import { ACADEMIC_STATUS, GENDER_LABEL, type Student, type SurveyQuestion } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { CreditCard } from '../components/CreditCard'
import { fmtDateTime } from './student/format'
import { StudentFormModal } from './StudentsPage'

export function StudentDetailPage() {
  const id = Number(useParams().id)
  const navigate = useNavigate()
  const canEdit = useHasRole('SUPER_ADMIN', 'DORM_MANAGER')
  const isManager = useHasRole('DORM_MANAGER')
  const seesCredit = useHasRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')
  const [editing, setEditing] = useState<Student | null>(null)
  const { data: s, isLoading } = useQuery({ queryKey: ['student', id], queryFn: () => api<Student>(`/admin/students/${id}`) })
  const questions = useQuery({
    queryKey: ['survey-questions'],
    queryFn: () => api<SurveyQuestion[]>('/admin/survey-questions'),
    enabled: isManager,
  })

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <Card
        loading={isLoading}
        title={s ? `${s.studentCode} — ${s.fullName}` : 'Sinh viên'}
        extra={
          <Space>
            <Button onClick={() => navigate('/students')}>Danh sách</Button>
            {canEdit && s && <Button type="primary" onClick={() => setEditing(s)}>Sửa</Button>}
          </Space>
        }
      >
        {s && (
          <Descriptions column={{ xs: 1, md: 2 }} bordered size="small">
            <Descriptions.Item label="Email">{s.email}</Descriptions.Item>
            <Descriptions.Item label="Giới tính">{GENDER_LABEL[s.gender]}</Descriptions.Item>
            <Descriptions.Item label="Khóa">{s.cohort}</Descriptions.Item>
            <Descriptions.Item label="Ngành">{s.major}</Descriptions.Item>
            <Descriptions.Item label="Trạng thái">
              <Tag color={ACADEMIC_STATUS[s.academicStatus].color}>{ACADEMIC_STATUS[s.academicStatus].label}</Tag>
            </Descriptions.Item>
            <Descriptions.Item label="Nhập từ file lúc">{s.importedAt ? fmtDateTime(s.importedAt) : '—'}</Descriptions.Item>
          </Descriptions>
        )}
      </Card>
      {isManager && s && (
        <Card title={`Khảo sát thói quen${s.lifestyleUpdatedAt ? ' — cập nhật ' + fmtDateTime(s.lifestyleUpdatedAt) : ''}`}>
          {s.lifestyle ? (
            <Table
              rowKey="code"
              size="small"
              pagination={false}
              dataSource={(questions.data ?? []).filter((q) => s.lifestyle![q.code] !== undefined)}
              columns={[
                { title: 'Câu hỏi', dataIndex: 'text', render: (t: string, q: SurveyQuestion) => (q.active ? t : <>{t} <Tag>đã vô hiệu hóa</Tag></>) },
                { title: '1', dataIndex: 'lowLabel' },
                { title: 'Trả lời', key: 'answer', align: 'center', render: (_: unknown, q: SurveyQuestion) => <b>{s.lifestyle![q.code]}</b> },
                { title: '5', dataIndex: 'highLabel' },
              ]}
            />
          ) : (
            <Empty description="Sinh viên chưa làm khảo sát" />
          )}
        </Card>
      )}
      {seesCredit && <CreditCard path={`/admin/students/${id}/credit`} studentId={id} />}
      <StudentFormModal student={editing} onClose={() => setEditing(null)} />
    </Space>
  )
}
