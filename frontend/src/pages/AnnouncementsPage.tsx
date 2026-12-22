import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App, Button, Checkbox, DatePicker, Form, Input, Modal, Select, Space } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { useRef, useState } from 'react'
import { api } from '../api/client'
import { json, type AdminAnnouncement, type AnnouncementAudience, type AnnouncementCategory, type PageResult } from '../api/types'
import { AnnouncementDrawer } from '../components/AnnouncementDrawer'
import { DataTable } from '../components/ui/DataTable'
import { PageHeader } from '../components/ui/PageHeader'
import { QueryState } from '../components/ui/QueryState'
import { StatusTag } from '../components/ui/StatusTag'
import { AUDIENCES, audienceText, CATEGORIES, categoryLabel, statusLabel, statusTone } from '../lib/announcement'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { useCatalogs } from './RoomFormModal'

const SIZE = 20

/** Bảng tin for the dorm manager (spec 2026-12-22 bang-tin §5.4). */
export function AnnouncementsPage() {
  const [status, setStatus] = useState<'ACTIVE' | 'CLOSED'>()
  const [page, setPage] = useState(0)
  const [open, setOpen] = useState<AdminAnnouncement | null>(null)
  const [writing, setWriting] = useState(false)

  const params = new URLSearchParams({ page: String(page), size: String(SIZE) })
  if (status) params.set('status', status)
  const list = useQuery({
    queryKey: ['announcements', params.toString()],
    queryFn: () => api<PageResult<AdminAnnouncement>>(`/admin/announcements?${params}`),
  })

  return (
    <Space orientation="vertical" size="large" style={{ width: '100%' }}>
      <PageHeader title="Bảng tin" extra={<Button type="primary" onClick={() => setWriting(true)}>Đăng tin</Button>} />
      <Select allowClear placeholder="Mọi trạng thái" aria-label="Trạng thái" style={{ width: 200 }} value={status}
        onChange={(v) => { setStatus(v); setPage(0) }}
        options={[{ value: 'ACTIVE', label: 'Đang hiện' }, { value: 'CLOSED', label: 'Đã gỡ hoặc hết hạn' }]} />
      <QueryState query={list} errorText="Không tải được bảng tin.">
        {(data) => (
          <DataTable<AdminAnnouncement>
            rowKey="id"
            dataSource={data.items}
            locale={{ emptyText: 'Chưa có tin nào.' }}
            pagination={{ current: page + 1, pageSize: SIZE, total: data.total, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
            onRow={(a) => ({ onClick: () => setOpen(a), style: { cursor: 'pointer' } })}
            columns={[
              {
                title: 'Tiêu đề', dataIndex: 'title',
                render: (title: string, a) => (
                  <Space>
                    <Button type="link" data-testid={`open-${a.id}`} style={{ padding: 0, height: 'auto', whiteSpace: 'normal', overflowWrap: 'anywhere', textAlign: 'left' }}
                      onClick={(e) => { e.stopPropagation(); setOpen(a) }}>{title}</Button>
                    {a.pinned && a.status === 'ACTIVE' && <StatusTag tone="info">Ghim</StatusTag>}
                  </Space>
                ),
              },
              { title: 'Loại', dataIndex: 'category', render: categoryLabel },
              { title: 'Nhóm nhận', key: 'audience', render: (_: unknown, a) => audienceText(a) },
              { title: 'Trạng thái', dataIndex: 'status', render: (s: AdminAnnouncement['status']) => <StatusTag tone={statusTone(s)}>{statusLabel(s)}</StatusTag> },
              { title: 'Đăng lúc', dataIndex: 'createdAt', render: (d: string) => vnTime(d) },
              { title: 'Hết hạn', dataIndex: 'expiresOn', render: (d: string | null) => (d ? dayjs(d).format('DD/MM/YYYY') : '—') },
              { title: 'Đã đọc', dataIndex: 'readCount', align: 'right' },
            ]}
          />
        )}
      </QueryState>
      {/* A late answer about one post must not replace the post opened since. */}
      <AnnouncementDrawer post={open} onChange={(p) => setOpen((now) => (p && now?.id !== p.id ? now : p))} />
      <WriteModal open={writing} onClose={() => setWriting(false)} />
    </Space>
  )
}

interface Draft {
  category: AnnouncementCategory
  audience: AnnouncementAudience
  buildingIds?: number[]
  title: string
  body: string
  pinned: boolean
  expiresOn?: Dayjs | null
}

/** Write, then confirm: a push cannot be taken back. A refused post keeps what was typed. */
function WriteModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const { buildings } = useCatalogs()
  const [form] = Form.useForm<Draft>()
  const audience = Form.useWatch('audience', form)
  const [draft, setDraft] = useState<Draft | null>(null) // checked and waiting for the last yes
  const sending = useRef(false) // two clicks in one frame, before the button shows it is busy
  const post = useMutation({
    mutationFn: (d: Draft) => api<AdminAnnouncement>('/admin/announcements', json('POST', {
      category: d.category, audience: d.audience, buildingIds: d.audience === 'BUILDINGS' ? d.buildingIds : null,
      title: d.title, body: d.body, pinned: d.pinned, expiresOn: d.expiresOn ? d.expiresOn.format('YYYY-MM-DD') : null,
    })),
    onSuccess: () => {
      message.success('Đã đăng tin')
      form.resetFields()
      onClose()
      qc.invalidateQueries({ queryKey: ['announcements'] })
    },
    onError,
    onSettled: () => {
      sending.current = false
      setDraft(null)
    },
  })
  const send = () => {
    if (sending.current) return
    sending.current = true
    post.mutate(draft!)
  }

  return (
    <>
      <Modal title="Đăng tin" open={open} okText="Tiếp tục" cancelText="Đóng" onOk={() => form.submit()} onCancel={onClose}>
        <Form form={form} layout="vertical" onFinish={setDraft} initialValues={{ category: 'OPERATIONS', audience: 'ALL', pinned: false }}>
          <Form.Item name="category" label="Loại tin">
            <Select aria-label="Loại tin" options={CATEGORIES} />
          </Form.Item>
          <Form.Item name="audience" label="Nhóm nhận">
            <Select aria-label="Nhóm nhận" options={AUDIENCES} />
          </Form.Item>
          {audience === 'BUILDINGS' && (
            <Form.Item name="buildingIds" label="Tòa nhận tin" rules={[{ required: true, message: 'Chọn ít nhất một tòa' }]}>
              <Select mode="multiple" aria-label="Tòa nhận tin" optionFilterProp="label"
                options={buildings.map((b) => ({ value: b.id, label: b.code }))} />
            </Form.Item>
          )}
          <Form.Item name="title" label="Tiêu đề" rules={[{ required: true, whitespace: true, message: 'Nhập tiêu đề' }]}>
            <Input aria-label="Tiêu đề" maxLength={200} showCount />
          </Form.Item>
          <Form.Item name="body" label="Nội dung" rules={[{ required: true, whitespace: true, message: 'Nhập nội dung' }]}>
            <Input.TextArea aria-label="Nội dung" rows={6} maxLength={4000} showCount />
          </Form.Item>
          {/* No past-day check here: the server goes by its own (demo) clock. */}
          <Form.Item name="expiresOn" label="Hiện đến hết ngày" extra="Để trống: tin hiện tới khi bạn gỡ.">
            <DatePicker format="DD/MM/YYYY" />
          </Form.Item>
          <Form.Item name="pinned" valuePropName="checked" style={{ marginBottom: 0 }}>
            <Checkbox>Ghim lên đầu bảng tin</Checkbox>
          </Form.Item>
        </Form>
      </Modal>
      <Modal title="Đăng tin này?" open={draft !== null} okText="Đăng" cancelText="Quay lại sửa" confirmLoading={post.isPending}
        onOk={send} onCancel={() => { if (!post.isPending) setDraft(null) }}>
        Tin sẽ được đẩy tới điện thoại của sinh viên trong nhóm nhận. Gỡ tin không thu hồi được thông báo đã đẩy.
      </Modal>
    </>
  )
}
