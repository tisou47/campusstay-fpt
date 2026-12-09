import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Button, Card, Form, Input, Modal, Popconfirm, Select, Space, Table, Tag } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api/client'
import { ACADEMIC_STATUS, GENDER_LABEL, json, type PageResult, type Student } from '../api/types'
import { useHasRole } from '../auth/useHasRole'
import { useApiError } from '../lib/useApiError'
import { genderOptions } from './RoomFormModal'
import { StudentImportModal } from './StudentImportModal'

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
    <Card
      title="Sinh viên"
      extra={
        canEdit && (
          <Space>
            <Button onClick={() => setEditing({})}>Thêm sinh viên</Button>
            <Button type="primary" onClick={() => setImportOpen(true)}>Nhập từ file</Button>
          </Space>
        )
      }
    >
      <Space wrap style={{ marginBottom: 16 }}>
        <Input.Search allowClear placeholder="MSSV, họ tên, email" style={{ width: 260 }} onSearch={(v) => set({ q: v })} />
        <Input allowClear placeholder="Khóa (K18)" style={{ width: 120 }} onChange={(e) => set({ cohort: e.target.value.toUpperCase() })} />
        <Input allowClear placeholder="Ngành (SE)" style={{ width: 120 }} onChange={(e) => set({ major: e.target.value.toUpperCase() })} />
        <Select allowClear placeholder="Giới tính" style={{ width: 120 }} onChange={(v) => set({ gender: v })} options={genderOptions} />
        <Select allowClear placeholder="Trạng thái" style={{ width: 140 }} onChange={(v) => set({ status: v })} options={academicStatusOptions} />
      </Space>
      <Table
        rowKey="id"
        loading={isLoading}
        dataSource={data?.items}
        onRow={(s) => ({ onClick: () => navigate(`/students/${s.id}`), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: 50, total: data?.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
        columns={[
          { title: 'MSSV', dataIndex: 'studentCode' },
          { title: 'Họ tên', dataIndex: 'fullName' },
          { title: 'Email', dataIndex: 'email' },
          { title: 'Giới tính', dataIndex: 'gender', render: (g: Student['gender']) => GENDER_LABEL[g] },
          { title: 'Khóa', dataIndex: 'cohort' },
          { title: 'Ngành', dataIndex: 'major' },
          { title: 'Trạng thái', dataIndex: 'academicStatus', render: (s: Student['academicStatus']) => <Tag color={ACADEMIC_STATUS[s].color}>{ACADEMIC_STATUS[s].label}</Tag> },
          { title: 'Khảo sát', dataIndex: 'surveyDone', render: (d: boolean) => (d ? <Tag color="green">Đã làm</Tag> : <Tag>Chưa</Tag>) },
          ...(canEdit
            ? [{
                title: '',
                key: 'edit',
                render: (_: unknown, s: Student) => (
                  <Button size="small" onClick={(e) => { e.stopPropagation(); setEditing(s) }}>Sửa</Button>
                ),
              }]
            : []),
        ]}
      />
      <StudentFormModal student={editing} onClose={() => setEditing(null)} />
      <StudentImportModal open={importOpen} onClose={() => setImportOpen(false)} />
    </Card>
  )
}

export function StudentFormModal({ student, onClose }: { student: Partial<Student> | null; onClose: () => void }) {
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
