import { useQuery } from '@tanstack/react-query'
import { Typography } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { StatusTag } from '../components/ui/StatusTag'
import { api } from '../api/client'
import { GENDER_LABEL, type QuotaRow } from '../api/types'

/** Room type × gender quota, live (refreshes every 10 s). */
export function QuotaTab({ termId }: { termId: number }) {
  const { data, isLoading } = useQuery({
    queryKey: ['terms', termId, 'quota'],
    queryFn: () => api<QuotaRow[]>(`/admin/terms/${termId}/quota`),
    refetchInterval: 10_000,
  })
  return (
    <>
      <Typography.Paragraph type="secondary">
        Sức chứa = giường sẵn sàng của phòng đang hoạt động. Còn lại = sức chứa − booking − đang giữ chỗ − đã trả chờ xếp. Tự làm mới mỗi 10 giây.
      </Typography.Paragraph>
      <DataTable
        rowKey={(r) => `${r.roomTypeId}-${r.gender}`}
        loading={isLoading}
        dataSource={data}
        pagination={false}
        size="small"
        columns={[
          { title: 'Loại phòng', render: (_: unknown, r: QuotaRow) => `${r.roomTypeCode} — ${r.roomTypeName}` },
          { title: 'Giới tính', dataIndex: 'gender', render: (g: QuotaRow['gender']) => GENDER_LABEL[g] },
          { title: 'Sức chứa', dataIndex: 'capacity', align: 'right' },
          { title: 'Booking', dataIndex: 'booked', align: 'right' },
          { title: 'Đang giữ chỗ', dataIndex: 'holding', align: 'right' },
          { title: 'Đã trả chờ xếp', dataIndex: 'paidWaiting', align: 'right' },
          {
            title: 'Còn lại',
            dataIndex: 'remaining',
            align: 'right',
            render: (n: number) => <StatusTag tone={n > 0 ? 'success' : 'error'}>{n}</StatusTag>,
          },
        ]}
      />
    </>
  )
}
