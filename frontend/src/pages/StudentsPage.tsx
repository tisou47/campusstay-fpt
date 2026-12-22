import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button, Form, Input, Modal, Popconfirm, Select, Space } from 'antd'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api } from '../api/client'
import { ACADEMIC_STATUS, GENDER_LABEL, json, type PageResult, type Student } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { useApiError } from '../lib/useApiError'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { StatusTag, type Tone } from '../components/ui/StatusTag'
import { genderOptions } from './RoomFormModal'
import { StudentImportModal } from './StudentImportModal'

export const ACADEMIC_TONE: Record<Student['academicStatus'], Tone> = { ACTIVE: 'success', RESERVED: 'warning', DROPPED: 'error' }

export const academicStatusOptions = Object.entries(ACADEMIC_STATUS).map(([value, s]) => ({ value, label: s.label }))

interface Filters {
  q?: string
  cohort?: string
  major?: string
  gender?: string
  status?: string
}

export function StudentsPage() {
  const canEdit = useHasRole('SUPER_ADMIN', 'DORM_MANAGER')
  const navigate = useNavigate()
  const [filters, setFilters] = useState<Filters>({})
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<Partial<Student> | null>(null)
  const [importOpen, setImportOpen] = useState(false)
  const set = (patch: Filters) => {
    setFilters({ ...filters, ...patch })
    setPage(0)
  }

  const params = new URLSearchParams({ page: String(page), size: '50' })
  Object.entries(filters).forEach(([k, v]) => v && params.set(k, v))
  const { data, isLoading } = useQuery({
    queryKey: ['students', params.toString()],
    queryFn: () => api<PageResult<Student>>(`/admin/students?${params}`),
  })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Sinh viên" extra={canEdit && (
        <Space>
          <Button onClick={() => setEditing({})}>Thêm sinh viên</Button>
          <Button type="primary" onClick={() => setImportOpen(true)}>Nhập từ file</Button>
        </Space>
      )} />
      <Space wrap>
        <Input.Search allowClear placeholder="MSSV, họ tên, email" aria-label="Tìm sinh viên" style={{ width: 260 }} onSearch={(v) => set({ q: v })} />
        <Input allowClear placeholder="Khóa (K18)" aria-label="Khóa" style={{ width: 120 }} onChange={(e) => set({ cohort: e.target.value.toUpperCase() })} />
        <Input allowClear placeholder="Ngành (SE)" aria-label="Ngành" style={{ width: 120 }} onChange={(e) => set({ major: e.target.value.toUpperCase() })} />
        <Select allowClear placeholder="Giới tính" aria-label="Giới tính" style={{ width: 120 }} onChange={(v) => set({ gender: v })} options={genderOptions} />
        <Select allowClear placeholder="Trạng thái" aria-label="Trạng thái" style={{ width: 140 }} onChange={(v) => set({ status: v })} options={academicStatusOptions} />
      </Space>
      <DataTable<Student>
        rowKey="id"
        loading={isLoading}
        dataSource={data?.items}
        onRow={(s) => ({ onClick: () => navigate(`/students/${s.id}`), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: 50, total: data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        columns={[
          // The code is a real link, so a keyboard reaches the detail page too.
          { title: 'MSSV', dataIndex: 'studentCode', width: 110, render: (c: string, s) => <Link to={`/students/${s.id}`} onClick={(e) => e.stopPropagation()}>{c}</Link> },
          {
            title: 'Họ tên', dataIndex: 'fullName', ellipsis: true,
            render: (n: string, s) => (s.erased ? <StatusTag tone="neutral">Đã xóa dữ liệu</StatusTag> : n),
          },
          { title: 'Email', dataIndex: 'email', ellipsis: true },
          { title: 'Giới tính', dataIndex: 'gender', width: 96, render: (g: Student['gender']) => GENDER_LABEL[g] },
          { title: 'Khóa · Ngành', key: 'cohort', width: 120, render: (_: unknown, s) => `${s.cohort} · ${s.major}` },
          { title: 'Trạng thái', dataIndex: 'academicStatus', width: 116, render: (st: Student['academicStatus']) => <StatusTag tone={ACADEMIC_TONE[st]}>{ACADEMIC_STATUS[st].label}</StatusTag> },
          { title: 'Khảo sát', dataIndex: 'surveyDone', width: 96, render: (d: boolean) => (d ? <StatusTag tone="success">Đã làm</StatusTag> : <StatusTag tone="neutral">Chưa</StatusTag>) },
          ...(canEdit
            ? [{
                title: '',
                key: 'edit',
                width: 72,
                render: (_: unknown, s: Student) => !s.erased && (
                  <Button size="small" onClick={(e) => { e.stopPropagation(); setEditing(s) }}>Sửa</Button>
                ),
              }]
            : []),
        ]}
      />
      <StudentFormModal student={editing} onClose={() => setEditing(null)} />
      <StudentImportModal open={importOpen} onClose={() => setImportOpen(false)} />
    </Space>
  )
}

export function StudentFormModal({ student, onClose, onDeleted }: { student: Partial<Student> | null; onClose: () => void; onDeleted?: () => void }) {
  const qc = useQueryClient()
  const onError = useApiError()
  const [form] = Form.useForm()
  const isNew = !student?.id

  const save = useMutation({
    mutationFn: (values: Partial<Student>) =>
      isNew ? api('/admin/students', json('POST', values)) : api(`/admin/students/${student!.id}`, json('PUT', values)),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['students'] })
      qc.invalidateQueries({ queryKey: ['student'] })
      onClose()
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: () => api(`/admin/students/${student!.id}`, { method: 'DELETE' }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['students'] })
      onClose()
      onDeleted?.()
    },
    onError,
  })

  return (
    <Modal
      title={isNew ? 'Thêm sinh viên' : `Sửa sinh viên ${student?.studentCode ?? ''}`}
      open={student !== null}
      onCancel={onClose}
      onOk={() => form.submit()}
      confirmLoading={save.isPending}
      okText="Lưu"
      destroyOnHidden
      footer={(_, { OkBtn, CancelBtn }) => (
        <Space>
          {!isNew && (
            <Popconfirm title="Xóa sinh viên và tài khoản đăng nhập của họ?" onConfirm={() => remove.mutate()}>
              <Button danger>Xóa</Button>
            </Popconfirm>
          )}
          <CancelBtn />
          <OkBtn />
        </Space>
      )}
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{ academicStatus: 'ACTIVE', ...student }}
        onFinish={(v) => save.mutate(v)}
      >
        <Form.Item name="studentCode" label="MSSV" rules={[{ required: isNew }]} normalize={(v: string) => v?.toUpperCase()}
          extra={isNew ? 'Ví dụ SE180123. Không sửa được sau khi tạo.' : undefined}>
          <Input disabled={!isNew} placeholder="SE180123" />
        </Form.Item>
        <Form.Item name="fullName" label="Họ tên" rules={[{ required: true }]}>
          <Input />
        </Form.Item>
        <Form.Item name="email" label="Email" rules={[{ required: true }]} extra="Mã đăng nhập (OTP) được gửi tới email này.">
          <Input />
        </Form.Item>
        <Space wrap>
          <Form.Item name="gender" label="Giới tính" rules={[{ required: true }]}>
            <Select style={{ width: 120 }} options={genderOptions} />
          </Form.Item>
          <Form.Item name="cohort" label="Khóa" extra="Để trống: lấy theo MSSV">
            <Input style={{ width: 120 }} placeholder="K18" />
          </Form.Item>
          <Form.Item name="major" label="Ngành" extra="Để trống: lấy theo MSSV">
            <Input style={{ width: 120 }} placeholder="SE" />
          </Form.Item>
        </Space>
        <Form.Item name="academicStatus" label="Trạng thái học tập" extra="Thôi học: khóa đăng nhập ngay.">
          <Select style={{ width: 160 }} options={academicStatusOptions} />
        </Form.Item>
      </Form>
    </Modal>
  )
}
