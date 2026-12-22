import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Card, Collapse, Flex, Space, Typography } from 'antd'
import { api } from '../../api/client'
import { json, type Announcement, type AppNotification } from '../../api/types'
import { PageHeader } from '../../components/ui/PageHeader'
import { QueryState } from '../../components/ui/QueryState'
import { StatusTag } from '../../components/ui/StatusTag'
import { categoryLabel } from '../../lib/announcement'
import { useNotices } from '../../lib/notices'
import { useApiError } from '../../lib/useApiError'
import { fmtDateTime } from './format'

const LONG_TEXT = { whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' } as const

/** Bảng tin, then the student's own notifications (spec 2026-12-22 bang-tin §5.4). */
export function NotificationsPage() {
  const { announcements, notifications } = useNotices()
  const readPost = useMarkRead('announcements')
  const readMine = useMarkRead('notifications')

  return (
    <Space orientation="vertical" size={20} style={{ width: '100%' }}>
      <PageHeader title="Thông báo" />
      <Card title="Bảng tin">
        <QueryState query={announcements} errorText="Không tải được bảng tin." isEmpty={(d) => d.length === 0} empty="Chưa có tin nào.">
          {(posts) => (
            <Collapse ghost
              onChange={(open) => posts.filter((p) => !p.read && open.includes(String(p.id))).forEach((p) => readPost(p.id))}
              items={posts.map((p) => ({
                key: String(p.id),
                label: (
                  <Head item={p} meta={`${categoryLabel(p.category)} · ${fmtDateTime(p.createdAt)}`}>
                    {p.pinned && <StatusTag tone="info">Ghim</StatusTag>}
                  </Head>
                ),
                children: <Typography.Paragraph style={{ ...LONG_TEXT, margin: 0 }}>{p.body}</Typography.Paragraph>,
              }))} />
          )}
        </QueryState>
      </Card>
      <Card title="Thông báo của bạn">
        <QueryState query={notifications} errorText="Không tải được thông báo của bạn." isEmpty={(d) => d.length === 0} empty="Chưa có thông báo nào.">
          {(mine) => (
            <Flex vertical gap={16}>
              {mine.map((n) => (
                <button key={n.id} type="button" aria-disabled={n.read} onClick={() => { if (!n.read) readMine(n.id) }}
                  style={{ all: 'unset', cursor: n.read ? 'default' : 'pointer', outline: 'revert' }}>
                  <Head item={n} meta={fmtDateTime(n.createdAt)} />
                  <div style={LONG_TEXT}>{n.body}</div>
                </button>
              ))}
            </Flex>
          )}
        </QueryState>
      </Card>
    </Space>
  )
}

function Head({ item, meta, children }: { item: Announcement | AppNotification; meta: string; children?: ReactNode }) {
  return (
    <>
      <Flex gap={8} wrap align="center">
        <Typography.Text strong={!item.read} style={{ overflowWrap: 'anywhere' }}>{item.title}</Typography.Text>
        {children}
        {!item.read && <StatusTag tone="warning">Chưa đọc</StatusTag>}
      </Flex>
      <Typography.Text type="secondary" style={{ fontSize: 13 }}>{meta}</Typography.Text>
    </>
  )
}

function useMarkRead(kind: 'announcements' | 'notifications') {
  const qc = useQueryClient()
  const onError = useApiError()
  return useMutation({
    mutationFn: (id: number) => api(`/me/${kind}/${id}/read`, json('POST')),
    onSuccess: (_, id) => qc.setQueryData<{ id: number; read: boolean }[]>(['me', kind],
      (old) => old?.map((n) => (n.id === id ? { ...n, read: true } : n))),
    onError: (e) => {
      onError(e)
      qc.invalidateQueries({ queryKey: ['me', kind] }) // the post may have been taken down
    },
  }).mutate
}
