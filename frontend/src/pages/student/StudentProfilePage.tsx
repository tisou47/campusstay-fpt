import { useQuery } from '@tanstack/react-query'
import { Card, Descriptions, Tag, Typography } from 'antd'
import { api } from '../../api/client'
import { ACADEMIC_STATUS, GENDER_LABEL, type Student } from '../../api/types'

export function StudentProfilePage() {
  const { data, isLoading } = useQuery({ queryKey: ['me', 'profile'], queryFn: () => api<Student>('/me/profile') })
  return (
    <Card title="Hồ sơ của tôi" loading={isLoading}>
      {data && (
        <Descriptions column={1} bordered size="small">
          <Descriptions.Item label="MSSV">{data.studentCode}</Descriptions.Item>
          <Descriptions.Item label="Họ tên">{data.fullName}</Descriptions.Item>
          <Descriptions.Item label="Email">{data.email}</Descriptions.Item>
          <Descriptions.Item label="Giới tính">{GENDER_LABEL[data.gender]}</Descriptions.Item>
          <Descriptions.Item label="Khóa">{data.cohort}</Descriptions.Item>
          <Descriptions.Item label="Ngành">{data.major}</Descriptions.Item>
          <Descriptions.Item label="Trạng thái học tập">
            <Tag color={ACADEMIC_STATUS[data.academicStatus].color}>{ACADEMIC_STATUS[data.academicStatus].label}</Tag>
          </Descriptions.Item>
        </Descriptions>
      )}
      <Typography.Paragraph type="secondary" style={{ marginTop: 16 }}>Thông tin sai? Hãy liên hệ Ban quản lý KTX để được sửa.</Typography.Paragraph>
    </Card>
  )
}
