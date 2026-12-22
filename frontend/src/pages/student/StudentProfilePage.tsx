import { useQuery } from '@tanstack/react-query'
import { Card, Descriptions, Space, Typography } from 'antd'
import { api } from '../../api/client'
import { ACADEMIC_STATUS, GENDER_LABEL, type Student } from '../../api/types'
import { PrivacyCard } from '../../components/PrivacyCard'
import { PageHeader } from '../../components/ui/PageHeader'
import { QueryState } from '../../components/ui/QueryState'
import { StatusTag, toneFor } from '../../components/ui/StatusTag'

export function StudentProfilePage() {
  const query = useQuery({ queryKey: ['me', 'profile'], queryFn: () => api<Student>('/me/profile') })
  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      <PageHeader title="Hồ sơ của tôi" />
      <Card>
        <QueryState query={query} errorText="Không tải được hồ sơ.">
          {(data) => (
            <Descriptions column={1} size="small">
              <Descriptions.Item label="MSSV">{data.studentCode}</Descriptions.Item>
              <Descriptions.Item label="Họ tên">{data.fullName}</Descriptions.Item>
              <Descriptions.Item label="Email"><span style={{ overflowWrap: 'anywhere' }}>{data.email}</span></Descriptions.Item>
              <Descriptions.Item label="Giới tính">{GENDER_LABEL[data.gender]}</Descriptions.Item>
              <Descriptions.Item label="Khóa">{data.cohort}</Descriptions.Item>
              <Descriptions.Item label="Ngành">{data.major}</Descriptions.Item>
              <Descriptions.Item label="Trạng thái học tập">
                <StatusTag tone={toneFor(ACADEMIC_STATUS[data.academicStatus].color)}>{ACADEMIC_STATUS[data.academicStatus].label}</StatusTag>
              </Descriptions.Item>
            </Descriptions>
          )}
        </QueryState>
        <Typography.Paragraph type="secondary" style={{ margin: '16px 0 0' }}>Thông tin sai? Hãy liên hệ Ban quản lý KTX để được sửa.</Typography.Paragraph>
      </Card>
      <PrivacyCard />
    </Space>
  )
}
