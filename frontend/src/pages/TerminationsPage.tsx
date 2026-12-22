import { useQuery } from '@tanstack/react-query'
import { Button, Select, Space } from 'antd'
import dayjs from 'dayjs'
import { useState } from 'react'
import { api } from '../api/client'
import type { PageResult, TerminationDecision, TerminationReason } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { TerminationDrawer } from '../components/TerminationDrawer'
import { TerminationFormModal } from '../components/TerminationFormModal'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { TERMINATION_REASON, TERMINATION_STATUS } from '../lib/termination'

const SIZE = 20
type Status = TerminationDecision['status']

/** Buộc rời: staff read, the dorm manager decides (spec 2026-12-22 cham-dut-giua-ky §5.4). */
export function TerminationsPage() {
  const isManager = useHasRole('DORM_MANAGER')
  const [status, setStatus] = useState<Status>()
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState<TerminationDecision | null>(null)
  const [deciding, setDeciding] = useState(false)

  const params = new URLSearchParams({ page: String(page), size: String(SIZE) })
  if (status) params.set('status', status)
  const list = useQuery({
    queryKey: ['terminations', params.toString()],
    queryFn: () => api<PageResult<TerminationDecision>>(`/admin/terminations?${params}`),
  })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Buộc rời" extra={isManager && <Button type="primary" onClick={() => setDeciding(true)}>Ra quyết định</Button>} />
      <Select allowClear placeholder="Mọi trạng thái" aria-label="Trạng thái" style={{ width: 200 }} value={status}
        onChange={(v) => { setStatus(v); setPage(0) }}
        options={(Object.keys(TERMINATION_STATUS) as Status[]).map((value) => ({ value, label: TERMINATION_STATUS[value].label }))} />
      <QueryState query={list} errorText="Không tải được danh sách buộc rời.">
        {(data) => (
          <DataTable<TerminationDecision>
            rowKey="id"
            dataSource={data.items}
            locale={{ emptyText: 'Không có quyết định nào.' }}
            pagination={{ current: page + 1, pageSize: SIZE, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
            onRow={(d) => ({ onClick: () => setOpen(d), style: { cursor: 'pointer' } })}
            columns={[
              {
                title: 'MSSV', dataIndex: 'studentCode',
                render: (code: string, d) => (
                  <Button type="link" data-testid={`open-${d.id}`} style={{ padding: 0, height: 'auto' }}
                    onClick={(e) => { e.stopPropagation(); setOpen(d) }}>{code}</Button>
                ),
              },
              { title: 'Họ tên', dataIndex: 'fullName' },
              { title: 'Phòng', key: 'room', render: (_: unknown, d) => `${d.room} / ${d.bedLabel}` },
              { title: 'Kỳ', dataIndex: 'termName' },
              { title: 'Lý do', dataIndex: 'reason', render: (r: TerminationReason) => TERMINATION_REASON[r] },
              { title: 'Rời trước hết ngày', dataIndex: 'leaveBy', render: (d: string) => dayjs(d).format('DD/MM/YYYY') },
              { title: 'Người ra', dataIndex: 'createdBy' },
              { title: 'Trạng thái', dataIndex: 'status', render: (s: Status) => <StatusTag tone={TERMINATION_STATUS[s].tone}>{TERMINATION_STATUS[s].label}</StatusTag> },
            ]}
          />
        )}
      </QueryState>
      <TerminationDrawer decision={open} canCancel={isManager} onClose={() => setOpen(null)} />
      <TerminationFormModal open={deciding} onClose={() => setDeciding(false)} />
    </Space>
  )
}
