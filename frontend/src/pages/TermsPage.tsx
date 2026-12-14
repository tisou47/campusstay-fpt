import { useQuery } from '@tanstack/react-query'
import { Button, Space } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag, toneFor } from '../components/ui/StatusTag'
import dayjs from 'dayjs'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { TERM_STATUS, type Term } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { TermFormModal } from './TermFormModal'

export const fmtDate = (d: string | null) => (d ? dayjs(d).format('DD/MM/YYYY') : '—')
export const fmtDateTime = (d: string | null) => (d ? dayjs(d).format('DD/MM/YYYY HH:mm') : '—')

export function TermsPage() {
  const canEdit = useHasRole('DORM_MANAGER')
  const [creating, setCreating] = useState<Partial<Term> | null>(null)
  const terms = useQuery({ queryKey: ['terms'], queryFn: () => api<Term[]>('/admin/terms') })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Kỳ học" extra={canEdit && <Button type="primary" onClick={() => setCreating({})}>Thêm kỳ</Button>} />
      <QueryState query={terms} errorText="Không tải được danh sách kỳ học." isEmpty={(d) => d.length === 0} empty="Chưa có kỳ nào. Bấm Thêm kỳ để bắt đầu.">
        {(data) => (
      <DataTable<Term>
        rowKey="id"
        dataSource={data}
        pagination={false}
        columns={[
          // A real link, so the term opens from the keyboard too (was a row click).
          { title: 'Kỳ', dataIndex: 'name', render: (name: string, t: Term) => <Link to={`/terms/${t.id}`}>{name}</Link> },
          { title: 'Mã', dataIndex: 'code' },
          { title: 'Bắt đầu', dataIndex: 'startDate', render: fmtDate },
          { title: 'Kết thúc', dataIndex: 'endDate', render: fmtDate },
          { title: 'Mở đăng ký', dataIndex: 'registrationOpenAt', render: fmtDateTime },
          { title: 'Trạng thái', dataIndex: 'status', render: (s: Term['status']) => <StatusTag tone={toneFor(TERM_STATUS[s].color)}>{TERM_STATUS[s].label}</StatusTag> },
        ]}
      />
        )}
      </QueryState>
      <TermFormModal term={creating} onClose={() => setCreating(null)} />
    </Space>
  )
}
