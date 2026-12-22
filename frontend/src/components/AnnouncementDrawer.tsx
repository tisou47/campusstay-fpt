import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App, Button, Descriptions, Drawer, Popconfirm, Space, Typography } from 'antd'
import dayjs from 'dayjs'
import { api, ApiErrorResponse } from '../api/client'
import { json, type AdminAnnouncement } from '../api/types'
import { audienceText, categoryLabel, statusLabel, statusTone } from '../lib/announcement'
import { vnTime } from '../lib/tasks'
import { useApiError } from '../lib/useApiError'
import { StatusTag } from './ui/StatusTag'

/** One post in full, to pin or remove (spec 2026-12-22 bang-tin §5.4). `onChange(null)` closes it. */
export function AnnouncementDrawer({ post, onChange }: { post: AdminAnnouncement | null; onChange: (p: AdminAnnouncement | null) => void }) {
  const { message } = App.useApp()
  const onError = useApiError()
  const qc = useQueryClient()
  const act = useMutation({
    mutationFn: ({ path }: { path: 'pin' | 'unpin' | 'remove'; done: string }) =>
      api<AdminAnnouncement>(`/admin/announcements/${post!.id}/${path}`, json('POST')),
    onSuccess: (updated, v) => {
      message.success(v.done)
      onChange(updated)
    },
    onError: (e) => {
      onError(e)
      if (e instanceof ApiErrorResponse && e.code === 'ANNOUNCEMENT_CLOSED') onChange(null) // what is shown is out of date
    },
    onSettled: () => qc.invalidateQueries({ queryKey: ['announcements'] }),
  })

  return (
    <Drawer open={post !== null} onClose={() => onChange(null)} size="large" destroyOnHidden
      title={<span style={{ overflowWrap: 'anywhere' }}>{post?.title}</span>}>
      {post && (
        <Space orientation="vertical" size="large" style={{ width: '100%' }}>
          {post.status === 'ACTIVE' && (
            <Space wrap>
              <Button disabled={act.isPending} onClick={() => act.mutate(post.pinned
                ? { path: 'unpin', done: 'Đã bỏ ghim' } : { path: 'pin', done: 'Đã ghim tin' })}>
                {post.pinned ? 'Bỏ ghim' : 'Ghim lên đầu'}
              </Button>
              <Popconfirm title="Gỡ tin này?" description="Sinh viên không còn thấy tin và không thể đăng lại tin đã gỡ."
                okText="Đồng ý gỡ" cancelText="Đóng" onConfirm={() => act.mutate({ path: 'remove', done: 'Đã gỡ tin' })}>
                <Button danger disabled={act.isPending}>Gỡ tin</Button>
              </Popconfirm>
            </Space>
          )}
          <Typography.Paragraph style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', margin: 0 }}>{post.body}</Typography.Paragraph>
          <Descriptions column={1} size="small" bordered items={[
            { key: 'status', label: 'Trạng thái', children: <StatusTag tone={statusTone(post.status)}>{statusLabel(post.status)}</StatusTag> },
            { key: 'category', label: 'Loại tin', children: categoryLabel(post.category) },
            { key: 'audience', label: 'Nhóm nhận', children: audienceText(post) },
            { key: 'by', label: 'Người đăng', children: `${post.createdBy}, ${vnTime(post.createdAt)}` },
            { key: 'expires', label: 'Hiện đến hết ngày', children: post.expiresOn ? dayjs(post.expiresOn).format('DD/MM/YYYY') : 'Tới khi gỡ' },
            ...(post.removedAt ? [{ key: 'removed', label: 'Gỡ lúc', children: vnTime(post.removedAt) }] : []),
            { key: 'reads', label: 'Đã đọc', children: `${post.readCount} sinh viên` },
          ]} />
        </Space>
      )}
    </Drawer>
  )
}
