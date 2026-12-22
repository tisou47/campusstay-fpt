import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Descriptions, InputNumber, Popconfirm, Select, Space, Tabs } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag, toneFor } from '../components/ui/StatusTag'
import { useEffect, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import { Round2Card } from '../components/Round2Modal'
import { TERM_STATUS, json, type Term, type TermPrice, type TermStatus } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { formatVnd, moneyInput } from '../lib/format'
import { useApiError } from '../lib/useApiError'
import { AllocationTab } from './AllocationTab'
import { ApplicationsTab } from './ApplicationsTab'
import { OccupancyTab } from './OccupancyTab'
import { QuotaTab } from './QuotaTab'
import { TermFormModal } from './TermFormModal'
import { fmtDate, fmtDateTime } from './TermsPage'

const NEXT: Partial<Record<TermStatus, TermStatus>> = { DRAFT: 'OPEN', OPEN: 'ACTIVE', ACTIVE: 'CLOSED' }

export function TermDetailPage() {
  const id = Number(useParams().id)
  const [params] = useSearchParams()
  const canEdit = useHasRole('DORM_MANAGER')
  const navigate = useNavigate()
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [editing, setEditing] = useState<Term | null>(null)
  const termQuery = useQuery({ queryKey: ['terms', id], queryFn: () => api<Term>(`/admin/terms/${id}`) })

  const changeStatus = useMutation({
    mutationFn: (status: TermStatus) => api(`/admin/terms/${id}/status`, json('POST', { status })),
    onSuccess: () => {
      message.success('Đã chuyển trạng thái')
      qc.invalidateQueries({ queryKey: ['terms'] })
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: () => api(`/admin/terms/${id}`, { method: 'DELETE' }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['terms'] })
      navigate('/terms')
    },
    onError,
  })

  const term = termQuery.data
  if (!term) return <QueryState query={termQuery} errorText="Không tải được kỳ học.">{() => null}</QueryState>
  const next = NEXT[term.status]
  const editable = term.status === 'DRAFT' || term.status === 'OPEN'

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader
      title={
        <Space wrap>
          Kỳ {term.name}
          <StatusTag tone={toneFor(TERM_STATUS[term.status].color)}>{TERM_STATUS[term.status].label}</StatusTag>
        </Space>
      }
      extra={
        canEdit && (
          <Space wrap>
            {editable && <Button onClick={() => setEditing(term)}>Sửa</Button>}
            {term.status === 'DRAFT' && (
              <Popconfirm title={`Xóa kỳ ${term.name}?`} onConfirm={() => remove.mutate()}>
                <Button danger>Xóa</Button>
              </Popconfirm>
            )}
            {next && (
              <Popconfirm title={`Chuyển kỳ sang "${TERM_STATUS[next].label}"? Không thể quay lại.`} onConfirm={() => changeStatus.mutate(next)}>
                <Button type="primary" loading={changeStatus.isPending}>Chuyển sang: {TERM_STATUS[next].label}</Button>
              </Popconfirm>
            )}
          </Space>
        )
      }
      />
      <Tabs
        defaultActiveKey={params.get('tab') ?? undefined}
        items={[
          {
            key: 'info',
            label: 'Thông tin',
            children: (
              <>
                <Descriptions column={{ xs: 1, md: 2 }} bordered size="small">
                  <Descriptions.Item label="Mã">{term.code}</Descriptions.Item>
                  <Descriptions.Item label="Thời gian">{fmtDate(term.startDate)} – {fmtDate(term.endDate)}</Descriptions.Item>
                  <Descriptions.Item label="Mở gia hạn">{fmtDateTime(term.renewalOpenAt)}</Descriptions.Item>
                  <Descriptions.Item label="Đóng gia hạn">{fmtDateTime(term.renewalCloseAt)}</Descriptions.Item>
                  <Descriptions.Item label="Mở đăng ký mới">{fmtDateTime(term.registrationOpenAt)}</Descriptions.Item>
                  <Descriptions.Item label="Đóng đăng ký mới">{fmtDateTime(term.registrationCloseAt)}</Descriptions.Item>
                </Descriptions>
                <Round2Card term={term} canEdit={canEdit} />
              </>
            ),
          },
          { key: 'prices', label: 'Giá', children: <PricesTab term={term} canEdit={canEdit && editable} /> },
          { key: 'applications', label: 'Đơn đăng ký', children: <ApplicationsTab termId={term.id} /> },
          { key: 'quota', label: 'Suất', children: <QuotaTab termId={term.id} /> },
          { key: 'allocation', label: 'Xếp phòng', children: <AllocationTab termId={term.id} renewalCloseAt={term.renewalCloseAt} /> },
          { key: 'occupancy', label: 'Đang ở', children: <OccupancyTab termId={term.id} /> },
        ]}
      />
      <TermFormModal term={editing} onClose={() => setEditing(null)} />
    </Space>
  )
}

export function PricesTab({ term, canEdit }: { term: Term; canEdit: boolean }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [draft, setDraft] = useState<Record<number, number | null>>({})
  const [source, setSource] = useState<number>()
  const { data: prices, isLoading } = useQuery({
    queryKey: ['terms', term.id, 'prices'],
    queryFn: () => api<TermPrice[]>(`/admin/terms/${term.id}/prices`),
  })
  const { data: terms } = useQuery({ queryKey: ['terms'], queryFn: () => api<Term[]>('/admin/terms') })
  useEffect(() => {
    if (prices) setDraft(Object.fromEntries(prices.map((p) => [p.roomTypeId, p.price])))
  }, [prices])

  const refresh = () => qc.invalidateQueries({ queryKey: ['terms', term.id, 'prices'] })
  const save = useMutation({
    mutationFn: () =>
      api(`/admin/terms/${term.id}/prices`, json('PUT',
        // Only changed rows; null removes the price (lát 26 dòng 4).
        (prices ?? []).filter((p) => (draft[p.roomTypeId] ?? null) !== p.price)
          .map((p) => ({ roomTypeId: p.roomTypeId, price: draft[p.roomTypeId] ?? null })))),
    onSuccess: () => {
      message.success('Đã lưu giá')
      refresh()
    },
    onError,
  })
  const copy = useMutation({
    mutationFn: () => api<{ copied: number }>(`/admin/terms/${term.id}/prices/copy-from/${source}`, { method: 'POST' }),
    onSuccess: (r) => {
      message.success(`Đã chép ${r.copied} mức giá`)
      refresh()
    },
    onError,
  })

  return (
    <>
      {canEdit && (
        <Space style={{ marginBottom: 16 }} wrap>
          <Select
            placeholder="Chọn kỳ nguồn"
            style={{ width: 200 }}
            value={source}
            onChange={setSource}
            options={terms?.filter((t) => t.id !== term.id).map((t) => ({ value: t.id, label: t.name }))}
          />
          <Popconfirm title="Giá của kỳ nguồn sẽ ghi đè giá đang có ở kỳ này. Tiếp tục?" onConfirm={() => copy.mutate()} disabled={!source}>
            <Button disabled={!source} loading={copy.isPending}>Chép giá từ kỳ…</Button>
          </Popconfirm>
          <Button type="primary" onClick={() => save.mutate()} loading={save.isPending}>Lưu giá</Button>
        </Space>
      )}
      <DataTable
        rowKey="roomTypeId"
        loading={isLoading}
        dataSource={prices}
        pagination={false}
        columns={[
          { title: 'Loại phòng', dataIndex: 'roomTypeCode' },
          { title: 'Tên', dataIndex: 'roomTypeName' },
          { title: '', dataIndex: 'roomTypeActive', render: (a: boolean) => !a && <StatusTag tone="neutral">Vô hiệu hóa</StatusTag> },
          {
            title: 'Giá cả kỳ',
            key: 'price',
            render: (_: unknown, p: TermPrice) =>
              canEdit ? (
                <InputNumber
                  min={0}
                  style={{ width: 200 }}
                  suffix="₫"
                  {...moneyInput}
                  value={draft[p.roomTypeId] ?? undefined}
                  onChange={(v) => setDraft({ ...draft, [p.roomTypeId]: v == null ? null : Number(v) })}
                  placeholder="Chưa có giá"
                />
              ) : p.price == null ? (
                <StatusTag tone="error">Chưa có giá</StatusTag>
              ) : (
                formatVnd(p.price)
              ),
          },
        ]}
      />
    </>
  )
}
