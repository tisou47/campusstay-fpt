import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Checkbox, Input, InputNumber, Modal, Progress, Select, Space, Typography, Upload } from 'antd'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { StatusTag } from '../components/ui/StatusTag'
import { useEffect, useMemo, useState } from 'react'
import { api } from '../api/client'
import { json, type Building, type ReadingCsvReport, type ReadingRow, type UtilityPeriod } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { draftOf, mergeDrafts, monthLabel, readingProblem, type ReadingDraft } from '../lib/readings'
import { useApiError } from '../lib/useApiError'


/** Staff: monthly meter readings of one building (spec slice 8 §10), typed row by row or uploaded as CSV. */
const LABEL: Partial<Record<keyof ReadingDraft, string>> = {
  elecPrev: 'Điện đầu', elecCurr: 'Điện cuối', waterPrev: 'Nước đầu', waterCurr: 'Nước cuối',
}

export function UtilityReadingsPage() {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const canWrite = useHasRole('DORM_STAFF', 'DORM_MANAGER')
  const [pickedPeriod, setPeriodId] = useState<number>()
  const [pickedBuilding, setBuildingId] = useState<number>()
  const [drafts, setDrafts] = useState<Record<number, ReadingDraft>>({})
  const [report, setReport] = useState<ReadingCsvReport | null>(null)

  const periods = useQuery({ queryKey: ['utility-periods'], queryFn: () => api<UtilityPeriod[]>('/admin/utility-periods') })
  const buildings = useQuery({ queryKey: ['buildings'], queryFn: () => api<Building[]>('/admin/buildings') })
  const periodId = pickedPeriod ?? (periods.data?.find((p) => !p.locked) ?? periods.data?.[0])?.id
  const buildingId = pickedBuilding ?? buildings.data?.[0]?.id
  const key = ['utility-readings', periodId, buildingId]
  const rows = useQuery({
    queryKey: key,
    enabled: periodId != null && buildingId != null,
    queryFn: () => api<ReadingRow[]>(`/admin/utility-periods/${periodId}/readings?buildingId=${buildingId}`),
  })
  useEffect(() => {
    if (rows.data) setDrafts((d) => mergeDrafts(d, rows.data))
  }, [rows.data])

  const period = periods.data?.find((p) => p.id === periodId)
  const editable = canWrite && period != null && !period.locked
  const required = rows.data?.filter((r) => r.required) ?? []
  const entered = required.filter((r) => r.elecCurr != null).length

  const save = useMutation({
    mutationFn: ({ roomId, d }: { roomId: number; d: ReadingDraft }) =>
      api<ReadingRow>(`/admin/utility-periods/${periodId}/readings/${roomId}`, json('PUT', { ...d, note: d.note.trim() || null })),
    onSuccess: (r) => {
      setDrafts((d) => ({ ...d, [r.roomId]: draftOf(r) }))
      message.success(`Đã lưu phòng ${r.roomNumber}`)
      r.warnings.forEach((w) => message.warning(w))
      qc.invalidateQueries({ queryKey: key })
    },
    onError,
  })
  const upload = useMutation({
    mutationFn: (f: File) => {
      const body = new FormData()
      body.append('file', f)
      return api<ReadingCsvReport>(`/admin/utility-periods/${periodId}/readings/import`, { method: 'POST', body })
    },
    onSuccess: (r) => {
      setReport(r)
      if (r.saved > 0) setDrafts({})
      qc.invalidateQueries({ queryKey: ['utility-readings'] })
    },
    onError,
  })

  const set = (roomId: number, patch: Partial<ReadingDraft>) => setDrafts((all) => ({ ...all, [roomId]: { ...all[roomId], ...patch } }))
  const problems = useMemo(
    () => Object.fromEntries((rows.data ?? []).map((r) => [r.roomId, drafts[r.roomId] ? readingProblem(r, drafts[r.roomId]) : null])),
    [rows.data, drafts],
  )

  const number = (r: ReadingRow, field: keyof ReadingDraft, placeholder?: number | null, disabled = false) => {
    const p = problems[r.roomId]
    return (
      <InputNumber
        min={0}
        step={0.01}
        style={{ width: 110 }}
        aria-label={`${LABEL[field]} phòng ${r.roomNumber}`}
        value={drafts[r.roomId]?.[field] as number | null}
        placeholder={placeholder == null ? undefined : String(placeholder)}
        disabled={!editable || disabled}
        status={p ? (p.level === 'error' ? 'error' : 'warning') : undefined}
        onChange={(v) => set(r.roomId, { [field]: v } as Partial<ReadingDraft>)}
      />
    )
  }

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader
      title="Chỉ số điện nước"
      extra={
        <Space wrap>
          <Select
            aria-label="Tháng"
            style={{ width: 220 }}
            placeholder="Chọn tháng"
            value={periodId}
            onChange={(v) => { setDrafts({}); setPeriodId(v) }}
            options={periods.data?.map((p) => ({ value: p.id, label: [`Tháng ${monthLabel(p.month)}`, p.termName, p.locked ? 'Đã khóa' : 'Đang nhập'].filter(Boolean).join(' — ') }))}
          />
          <Select aria-label="Tòa" style={{ width: 160 }} placeholder="Chọn tòa" value={buildingId} onChange={(v) => { setDrafts({}); setBuildingId(v) }}
            options={buildings.data?.map((b) => ({ value: b.id, label: b.name }))} />
          {editable && (
            <Upload accept=".csv" maxCount={1} showUploadList={false} beforeUpload={(f) => { upload.mutate(f); return false }}>
              <Button loading={upload.isPending}>Tải file CSV</Button>
            </Upload>
          )}
        </Space>
      }
      />
      {periods.data?.length === 0 && <Alert type="info" showIcon title="Chưa có tháng nào mở để nhập chỉ số. Quản lý KTX mở tháng ở trang Chốt điện nước." />}
      {period && (
        <Space orientation="vertical" style={{ width: '100%' }}>
          <Space wrap>
            <Typography.Text>Đã nhập {entered}/{required.length} phòng có người ở</Typography.Text>
            <Progress percent={required.length ? Math.round((entered * 100) / required.length) : 100} style={{ width: 240 }} size="small" />
          </Space>
          {editable && (
            <Typography.Text type="secondary">
              Chỉ số đầu lấy từ tháng trước. Muốn sửa chỉ số đầu thì đánh dấu "Thay công tơ" và ghi lý do.
              File CSV gồm các cột building_code, room_number, elec_curr, water_curr (tùy chọn elec_prev, water_prev, meter_replaced, note);
              có một dòng lỗi thì không dòng nào được ghi.
            </Typography.Text>
          )}
          <DataTable
            rowKey="roomId"
            size="small"
            loading={rows.isLoading}
            dataSource={rows.data}
            pagination={false}
            columns={[
              {
                // Fixed widths: the grid fits a 1366px laptop without sideways scrolling (lát 28, spec 5.3).
                title: 'Phòng',
                width: 100,
                render: (_: unknown, r: ReadingRow) => (
                  <Space orientation="vertical" size={0}>
                    <Typography.Text strong>{r.roomNumber}</Typography.Text>
                    {r.required ? <StatusTag tone="info">{r.nights} đêm-người</StatusTag> : <StatusTag tone="neutral">Trống</StatusTag>}
                  </Space>
                ),
              },
              { title: 'Điện đầu (kWh)', width: 128, render: (_: unknown, r: ReadingRow) => number(r, 'elecPrev', r.autoElecPrev, r.autoElecPrev != null && !drafts[r.roomId]?.meterReplaced) },
              { title: 'Điện cuối (kWh)', width: 128, render: (_: unknown, r: ReadingRow) => number(r, 'elecCurr') },
              { title: 'Nước đầu (m³)', width: 128, render: (_: unknown, r: ReadingRow) => number(r, 'waterPrev', r.autoWaterPrev, r.autoWaterPrev != null && !drafts[r.roomId]?.meterReplaced) },
              { title: 'Nước cuối (m³)', width: 128, render: (_: unknown, r: ReadingRow) => number(r, 'waterCurr') },
              {
                title: 'Thay công tơ',
                width: 150,
                render: (_: unknown, r: ReadingRow) => (
                  <Space orientation="vertical" size={4}>
                    <Checkbox disabled={!editable} checked={drafts[r.roomId]?.meterReplaced}
                      onChange={(e) => set(r.roomId, { meterReplaced: e.target.checked })}>Thay công tơ</Checkbox>
                    {drafts[r.roomId]?.meterReplaced && (
                      <Input size="small" placeholder="Lý do" disabled={!editable} value={drafts[r.roomId]?.note}
                        onChange={(e) => set(r.roomId, { note: e.target.value })} />
                    )}
                  </Space>
                ),
              },
              {
                title: 'Kiểm tra',
                render: (_: unknown, r: ReadingRow) => {
                  const p = problems[r.roomId]
                  if (p) return <Typography.Text type={p.level === 'error' ? 'danger' : 'warning'}>{p.message}</Typography.Text>
                  return r.elecCurr != null ? <StatusTag tone="success">Đã lưu</StatusTag> : r.required ? <StatusTag tone="warning">Chưa nhập</StatusTag> : null
                },
              },
              ...(editable
                ? [{
                    title: '',
                    key: 'save',
                    width: 72,
                    render: (_: unknown, r: ReadingRow) => {
                      const d = drafts[r.roomId]
                      const blocked = !d || d.elecCurr == null || d.waterCurr == null || problems[r.roomId]?.level === 'error'
                      return <Button size="small" type="primary" disabled={blocked} loading={save.isPending && save.variables?.roomId === r.roomId}
                        onClick={() => save.mutate({ roomId: r.roomId, d })}>Lưu</Button>
                    },
                  }]
                : []),
            ]}
          />
        </Space>
      )}
      <Modal open={report != null} title="Kết quả tải file CSV" onCancel={() => setReport(null)} footer={<Button type="primary" onClick={() => setReport(null)}>Đóng</Button>}>
        {report && (
          <Space orientation="vertical" style={{ width: '100%' }}>
            {report.errors.length > 0
              ? <Alert type="error" showIcon title={`Có ${report.errors.length} lỗi nên không dòng nào được ghi (${report.total} dòng)`} />
              : <Alert type="success" showIcon title={`Đã ghi ${report.saved}/${report.total} phòng`} />}
            {[...report.errors.map((e) => ({ ...e, level: 'Lỗi' })), ...report.warnings.map((w) => ({ ...w, level: 'Cảnh báo' }))].length > 0 && (
              <DataTable size="small" pagination={false} rowKey={(i) => `${i.level}-${i.row}-${i.column}-${i.message}`}
                dataSource={[...report.errors.map((e) => ({ ...e, level: 'Lỗi' })), ...report.warnings.map((w) => ({ ...w, level: 'Cảnh báo' }))]}
                columns={[
                  { title: 'Dòng', dataIndex: 'row' },
                  { title: 'Loại', dataIndex: 'level' },
                  { title: 'Giá trị', dataIndex: 'value' },
                  { title: 'Nội dung', dataIndex: 'message' },
                ]} />
            )}
          </Space>
        )}
      </Modal>
    </Space>
  )
}
