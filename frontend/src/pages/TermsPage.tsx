import { useQuery } from '@tanstack/react-query'
import { Button, Card, Table, Tag } from 'antd'
import dayjs from 'dayjs'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api/client'
import { TERM_STATUS, type Term } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { TermFormModal } from './TermFormModal'

export const fmtDate = (d: string | null) => (d ? dayjs(d).format('DD/MM/YYYY') : '—')
export const fmtDateTime = (d: string | null) => (d ? dayjs(d).format('DD/MM/YYYY HH:mm') : '—')

export function TermsPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const navigate = useNavigate()
  const [creating, setCreating] = useState<Partial<Term> | null>(null)
  const { data, isLoading } = useQuery({ queryKey: ['terms'], queryFn: () => api<Term[]>('/admin/terms') })

  return (
    <Card title="Kỳ học" extra={canEdit && <Button type="primary" onClick={() => setCreating({})}>Thêm kỳ</Button>}>
      <Table
        rowKey="id"
        loading={isLoading}
        dataSource={data}
        pagination={false}
        onRow={(t) => ({ onClick: () => navigate(`/terms/${t.id}`), style: { cursor: 'pointer' } })}
        columns={[
          { title: 'Kỳ', dataIndex: 'name' },
          { title: 'Mã', dataIndex: 'code' },
          { title: 'Bắt đầu', dataIndex: 'startDate', render: fmtDate },
          { title: 'Kết thúc', dataIndex: 'endDate', render: fmtDate },
          { title: 'Mở đăng ký', dataIndex: 'registrationOpenAt', render: fmtDateTime },
          { title: 'Trạng thái', dataIndex: 'status', render: (s: Term['status']) => <Tag color={TERM_STATUS[s].color}>{TERM_STATUS[s].label}</Tag> },
        ]}
      />
      <TermFormModal term={creating} onClose={() => setCreating(null)} />
    </Card>
  )
}
