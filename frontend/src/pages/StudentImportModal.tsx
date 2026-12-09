import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Alert, App, Button, Modal, Space, Statistic, Table, Upload } from 'antd'
import { useState } from 'react'
import { api, download } from '../api/client'
import type { ImportIssue, ImportReport } from '../api/types'
import { useApiError } from '../lib/useApiError'

const issueColumns = [
  { title: 'Dòng', dataIndex: 'row', width: 70 },
  { title: 'Cột', dataIndex: 'column', width: 110 },
  { title: 'Giá trị', dataIndex: 'value', width: 160 },
  { title: 'Lý do', dataIndex: 'message' },
]

/** Pick a file → preview (dryRun) → confirm the same file. */
export function StudentImportModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const { message } = App.useApp()
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState<ImportReport | null>(null)

  const run = useMutation({
    mutationFn: ({ f, dryRun }: { f: File; dryRun: boolean }) => {
      const body = new FormData()
      body.append('file', f)
      return api<ImportReport>(`/admin/students/import?dryRun=${dryRun}`, { method: 'POST', body })
    },
    onError,
  })

  function close() {
    setFile(null)
    setPreview(null)
    onClose()
  }

  function pick(f: File) {
    setPreview(null)
    if (f.size > 5 * 1024 * 1024) {
      setFile(null)
      message.error('File vượt quá 5 MB')
      return false
    }
    setFile(f)
    run.mutate({ f, dryRun: true }, { onSuccess: setPreview })
    return false // keep the file here; nothing is uploaded until the preview call above
  }

  function confirm() {
    run.mutate(
      { f: file!, dryRun: false },
      {
        onSuccess: (r) => {
          message.success(`Đã nhập: ${r.created} tạo mới, ${r.updated} cập nhật, ${r.unchanged} không đổi, ${r.errors.length} lỗi bỏ qua`)
          qc.invalidateQueries({ queryKey: ['students'] })
          close()
        },
      },
    )
  }

  const validRows = preview ? preview.created + preview.updated + preview.unchanged : 0
  const rowsWithErrors = preview ? new Set(preview.errors.map((e) => e.row)).size : 0

  return (
    <Modal
      title="Nhập sinh viên từ file"
      open={open}
      onCancel={close}
      width={860}
      footer={
        <Space>
          <Button onClick={close}>Hủy</Button>
          <Button type="primary" disabled={!preview || validRows === 0} loading={run.isPending && !!preview} onClick={confirm}>
            Xác nhận nhập
          </Button>
        </Space>
      }
    >
      <Space orientation="vertical" style={{ width: '100%' }}>
        <Alert
          type="info"
          showIcon
          title="File .xlsx hoặc .csv (UTF-8), tối đa 5 MB và 5.000 dòng. Dòng 1 là tiêu đề: MSSV, Họ tên, Email, Giới tính, Khóa, Ngành, Trạng thái. Khóa/Ngành để trống thì lấy theo MSSV."
        />
        <Space>
          <Upload accept=".xlsx,.csv" maxCount={1} showUploadList={false} beforeUpload={pick}>
            <Button loading={run.isPending && !preview}>{file ? 'Chọn file khác' : 'Chọn file'}</Button>
          </Upload>
          {file && <span>{file.name}</span>}
          <Button type="link" onClick={() => download('/admin/students/import-template', 'mau-nhap-sinh-vien.xlsx').catch(onError)}>
            Tải file mẫu
          </Button>
        </Space>
        {preview && (
          <>
            <Space size="large" wrap>
              <Statistic title="Tổng số dòng" value={preview.total} />
              <Statistic title="Tạo mới" value={preview.created} />
              <Statistic title="Cập nhật" value={preview.updated} />
              <Statistic title="Không đổi" value={preview.unchanged} />
              <Statistic title="Dòng lỗi (bỏ qua)" value={rowsWithErrors} />
            </Space>
            {validRows === 0 && <Alert type="error" showIcon title="File không có dòng hợp lệ nào để nhập." />}
            {preview.errors.length > 0 && (
              <Table<ImportIssue> size="small" rowKey={(e) => `${e.row}-${e.column}-${e.message}`} columns={issueColumns}
                dataSource={preview.errors} pagination={{ pageSize: 10 }} title={() => 'Lỗi — các dòng này sẽ bị bỏ qua'} />
            )}
            {preview.warnings.length > 0 && (
              <Table<ImportIssue> size="small" rowKey={(e) => `${e.row}-${e.column}`} columns={issueColumns}
                dataSource={preview.warnings} pagination={{ pageSize: 10 }} title={() => 'Cảnh báo — vẫn được nhập'} />
            )}
          </>
        )}
      </Space>
    </Modal>
  )
}
