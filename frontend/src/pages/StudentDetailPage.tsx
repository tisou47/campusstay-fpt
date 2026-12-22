import { useQuery } from '@tanstack/react-query'
import { Button, Card, Descriptions, Empty, Space, Table } from 'antd'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client'
import { ACADEMIC_STATUS, GENDER_LABEL, type Student, type SurveyQuestion } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { CreditCard } from '../components/CreditCard'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { fmtDateTime } from './student/format'
import { ACADEMIC_TONE, StudentFormModal } from './StudentsPage'

export function StudentDetailPage() {
  const id = Number(useParams().id)
  const navigate = useNavigate()
  const canEdit = useHasRole('SUPER_ADMIN', 'DORM_MANAGER')
  const isManager = useHasRole('DORM_MANAGER')
  const seesCredit = useHasRole('DORM_STAFF', 'DORM_MANAGER', 'ACCOUNTANT')
  const [editing, setEditing] = useState<Student | null>(null)
  const student = useQuery({ queryKey: ['student', id], queryFn: () => api<Student>(`/admin/students/${id}`) })
  const s = student.data
  const questions = useQuery({
    queryKey: ['survey-questions'],
    queryFn: () => api<SurveyQuestion[]>('/admin/survey-questions'),
    enabled: isManager,
  })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader
        title={s ? `${s.studentCode} — ${s.fullName}` : 'Sinh viên'}
        extra={
          <Space>
            <Button onClick={() => navigate('/students')}>Danh sách</Button>
            {s?.erased && <StatusTag tone="neutral">Đã xóa dữ liệu</StatusTag>}
            {canEdit && s && !s.erased && <Button type="primary" onClick={() => setEditing(s)}>Sửa</Button>}
          </Space>
        }
      />
      <Card title="Thông tin">
        <QueryState query={student} errorText="Không tải được thông tin sinh viên.">
          {(s) => (
            <Descriptions column={{ xs: 1, md: 2, xl: 3 }} size="small">
              <Descriptions.Item label="Email">{s.email}</Descriptions.Item>
              <Descriptions.Item label="Giới tính">{GENDER_LABEL[s.gender]}</Descriptions.Item>
              <Descriptions.Item label="Trạng thái">
                <StatusTag tone={ACADEMIC_TONE[s.academicStatus]}>{ACADEMIC_STATUS[s.academicStatus].label}</StatusTag>
              </Descriptions.Item>
              <Descriptions.Item label="Khóa">{s.cohort}</Descriptions.Item>
              <Descriptions.Item label="Ngành">{s.major}</Descriptions.Item>
              <Descriptions.Item label="Nhập từ file lúc">{s.importedAt ? fmtDateTime(s.importedAt) : '—'}</Descriptions.Item>
            </Descriptions>
          )}
        </QueryState>
      </Card>
      {seesCredit && s && <CreditCard path={`/admin/students/${id}/credit`} studentId={id} />}
      {isManager && s && (
        <Card title={`Khảo sát thói quen${s.lifestyleUpdatedAt ? ' — cập nhật ' + fmtDateTime(s.lifestyleUpdatedAt) : ''}`}>
          {s.lifestyle ? (
            <QueryState query={questions} errorText="Không tải được câu hỏi khảo sát.">
              {(qs) => (
                <Table
                  rowKey="code"
                  size="small"
                  pagination={false}
                  dataSource={qs.filter((q) => s.lifestyle![q.code] !== undefined)}
                  columns={[
                    { title: 'Câu hỏi', dataIndex: 'text', render: (t: string, q: SurveyQuestion) => (q.active ? t : <>{t} <StatusTag tone="neutral">đã vô hiệu hóa</StatusTag></>) },
                    { title: '1', dataIndex: 'lowLabel' },
                    { title: 'Trả lời', key: 'answer', align: 'center', render: (_: unknown, q: SurveyQuestion) => <b>{s.lifestyle![q.code]}</b> },
                    { title: '5', dataIndex: 'highLabel' },
                  ]}
                />
              )}
            </QueryState>
          ) : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Sinh viên chưa làm khảo sát." />
          )}
        </Card>
      )}
      <StudentFormModal student={editing} onClose={() => setEditing(null)} onDeleted={() => {
        // Just leave: clearing the cached query while this page still watches it would refetch the deleted student (404).
        navigate('/students')
      }} />
    </Space>
  )
}
