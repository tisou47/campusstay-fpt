import { useQuery } from '@tanstack/react-query'
import { Select } from 'antd'
import { useState } from 'react'
import { api } from '../api/client'
import { invoiceStatusLabel, type Invoice, type PageResult } from '../api/types'
import { formatVnd } from '../lib/format'

/** Finds an invoice by code, student code or name. `initial`: an invoice already chosen, shown before any search. */
export function InvoiceSearchSelect({ value, onChange, initial }: {
  value: number | null
  onChange: (id: number | null) => void
  initial?: { id: number; code: string } | null
}) {
  const [q, setQ] = useState('')
  const { data: found, isFetching } = useQuery({
    queryKey: ['payments', 'invoice-search', q],
    queryFn: () => api<PageResult<Invoice>>(`/admin/invoices?size=20&q=${encodeURIComponent(q)}`),
    enabled: q.trim().length >= 2,
  })
  const options = (found?.items ?? []).map((i) => ({
    value: i.id,
    label: `${i.code} — ${i.studentCode} ${i.fullName} — kỳ ${i.termName} — còn ${formatVnd(i.remaining)} (${invoiceStatusLabel(i.status, i.paidAmount)})`,
  }))
  if (initial && !options.some((o) => o.value === initial.id)) options.unshift({ value: initial.id, label: initial.code })
  return (
    <Select
      showSearch={{ filterOption: false, onSearch: setQ }}
      style={{ width: '100%' }}
      placeholder="Tìm hóa đơn theo mã, MSSV hoặc họ tên"
      aria-label="Hóa đơn"
      loading={isFetching}
      value={value}
      onChange={onChange}
      notFoundContent={q.trim().length < 2 ? 'Nhập ít nhất 2 ký tự' : 'Không có hóa đơn'}
      options={options}
    />
  )
}
