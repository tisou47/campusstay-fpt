import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, Button, DatePicker, Input, Select, Skeleton, Space, Typography } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import dayjs from 'dayjs'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import type { AuditCheck, AuditEntry, PageResult } from '../api/types'
import { AUDIT_ACTION_LABELS, AUDIT_TARGET_LABELS, ROLE_LABELS, checkSummary } from '../lib/auditLabels'
import { formatZoned } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { PageHeader } from '../components/ui/PageHeader'
import { LoadError } from '../components/ui/QueryState'

const options = (labels: Record<string, string>) => Object.entries(labels).map(([value, label]) => ({ value, label }))
const vnTime = (iso: string) => formatZoned(iso, 'Asia/Ho_Chi_Minh')

/** Slice 15 spec 6.2: who did what, when (real time), and whether the log is still intact. `?id=` shows one row. */
export function AuditLogPage() {
  const [search, setSearch] = useSearchParams()
  const [filters, setFilters] = useState<Record<string, string | undefined>>({})
  const [page, setPage] = useState(0)
  const id = search.get('id')
  const set = (patch: Record<string, string | undefined>) => {
    setFilters({ ...filters, ...patch })
    setPage(0)
  }
  const params = new URLSearchParams(id ? { id } : { page: String(page), size: '50' })
  if (!id) Object.entries(filters).forEach(([k, v]) => v && params.set(k, v))
  const log = useQuery({
    queryKey: ['audit-log', params.toString()],
    queryFn: () => api<PageResult<AuditEntry>>(`/admin/audit-log?${params}`),
    placeholderData: keepPreviousData, // a new filter or page keeps the table, which shows its own spinner
  })

  return (
    <Space orientation="vertical" size="middle" style={{ width: '100%' }}>
      <div>
        <PageHeader title="Nhật ký kiểm toán" />
        <Typography.Text type="secondary">Giờ thật, không theo đồng hồ demo. Nhật ký chỉ được thêm, không ai sửa hoặc xóa được trên web.</Typography.Text>
      </div>
      <CheckBanner />
      {id ? (
        <Space>
          <Typography.Text>Đang xem dòng {id}</Typography.Text>
          <Button size="small" onClick={() => setSearch({})}>Xem tất cả</Button>
        </Space>
      ) : (
        <Space wrap>
          <Select allowClear showSearch={{ optionFilterProp: 'label' }} placeholder="Hành động" style={{ width: 260 }}
            value={filters.action} options={options(AUDIT_ACTION_LABELS)} onChange={(v) => set({ action: v })} />
          <Select allowClear placeholder="Loại đối tượng" style={{ width: 160 }} value={filters.targetType}
            options={options(AUDIT_TARGET_LABELS)} onChange={(v) => set({ targetType: v })} />
          <Input.Search allowClear placeholder="Mã đối tượng" style={{ width: 160 }} defaultValue={filters.targetId} onSearch={(v) => set({ targetId: v })} />
          <Input.Search allowClear placeholder="Người làm: email, MSSV" style={{ width: 220 }} defaultValue={filters.actor} onSearch={(v) => set({ actor: v })} />
          <DatePicker.RangePicker format="DD/MM/YYYY" allowEmpty={[true, true]}
            value={[filters.from ? dayjs(filters.from) : null, filters.to ? dayjs(filters.to) : null]}
            onChange={(r) => set({ from: r?.[0]?.format('YYYY-MM-DD'), to: r?.[1]?.format('YYYY-MM-DD') })} />
        </Space>
      )}
      {log.isError ? <LoadError text="Không tải được nhật ký." onRetry={() => log.refetch()} retrying={log.isFetching} />
        : log.data === undefined ? <Skeleton active title={false} paragraph={{ rows: 8 }} /> : <DataTable
        scroll={{ x: 'max-content' }}
        rowKey="id"
        size="small"
        loading={log.isFetching}
        locale={{ emptyText: 'Không có dòng nhật ký nào khớp bộ lọc.' }}
        dataSource={log.data?.items}
        pagination={id ? false : { current: page + 1, pageSize: 50, total: log.data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        expandable={{
          expandedRowRender: (e) => <States entry={e} />,
          rowExpandable: (e) => e.before !== null || e.after !== null,
        }}
        columns={[
          { title: 'Dòng', dataIndex: 'id' },
          { title: 'Thời điểm', dataIndex: 'occurredAt', render: vnTime },
          { title: 'Người làm', dataIndex: 'actor', render: (a: string | null) => a ?? 'Hệ thống' },
          {
            title: 'Vai trò',
            dataIndex: 'actorRoles',
            // Wrapped: an account with every role must not push the action off the screen.
            render: (r: string | null) => <div style={{ width: 130 }}>{r?.split(',').map((x) => ROLE_LABELS[x] ?? x).join(', ') ?? '—'}</div>,
          },
          { title: 'Hành động', dataIndex: 'action', render: (a: string) => AUDIT_ACTION_LABELS[a] ?? a },
          { title: 'Đối tượng', dataIndex: 'targetType', render: (t: string, e) => `${AUDIT_TARGET_LABELS[t] ?? t} ${e.targetId}` },
          { title: 'Lý do', dataIndex: 'reason', render: (r: string | null) => r ?? '—' },
        ]}
      />}
    </Space>
  )
}

function States({ entry }: { entry: AuditEntry }) {
  return (
    <Space align="start" size="large" wrap>
      {([['Trước', entry.before], ['Sau', entry.after]] as const).map(([title, value]) => (
        <div key={title}>
          <Typography.Text strong>{title}</Typography.Text>
          <pre style={{ margin: 0, whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{value === null ? '—' : JSON.stringify(value, null, 2)}</pre>
        </div>
      ))}
    </Space>
  )
}

function CheckBanner() {
  const qc = useQueryClient()
  const onError = useApiError()
  // null: no check ran yet (the API answers 204).
  const { data: check, isLoading, isError, isFetching, refetch } = useQuery({
    queryKey: ['audit-check'],
    queryFn: async () => (await api<AuditCheck | undefined>('/admin/audit-log/check')) ?? null,
  })
  const run = useMutation({
    mutationFn: () => api<AuditCheck>('/admin/audit-log/check', { method: 'POST' }),
    onSuccess: (c) => {
      qc.setQueryData(['audit-check'], c)
      qc.invalidateQueries({ queryKey: ['audit-log'] })
      qc.invalidateQueries({ queryKey: ['dashboard', 'todo'] })
    },
    onError,
  })
  const button = <Button loading={run.isPending} onClick={() => run.mutate()}>Kiểm tra toàn vẹn</Button>
  if (isLoading) return <Skeleton active title={false} paragraph={{ rows: 1 }} />
  // Lát 27, dòng 62: an error is not "never checked" (204).
  if (isError) {
    return (
      <Alert type="error" showIcon role="alert" title="Không tải được kết quả kiểm tra."
        action={<Space><Button loading={isFetching} onClick={() => refetch()}>Thử lại</Button>{button}</Space>} />
    )
  }
  if (!check) return <Alert type="info" showIcon title="Chưa kiểm tra lần nào" action={button} />
  return (
    <Alert
      type={check.passed ? 'success' : 'error'}
      showIcon
      title={checkSummary(check)}
      action={button}
      description={
        <>
          <div>Kiểm tra lúc {vnTime(check.checkedAt)}, {check.checkedBy ? `bởi ${check.checkedBy}` : 'tự động'}.</div>
          {(check.errorKind === 'CONTENT' || check.errorKind === 'LINK') && <Link to={`/audit-log?id=${check.brokenId}`}>Xem dòng {check.brokenId}</Link>}
          {check.badPhotos.map((p) => (
            <div key={p.auditId}>
              Ảnh {p.photoId} {p.problem === 'MISSING' ? 'không còn trên máy chủ' : 'đã bị sửa'}. <Link to={`/audit-log?id=${p.auditId}`}>Xem dòng {p.auditId}</Link>
            </div>
          ))}
          {check.oldPhotoCount > 0 && <div>{check.oldPhotoCount} ảnh cũ chưa được nhật ký phủ (tải lên trước khi có tính năng này).</div>}
        </>
      }
    />
  )
}
