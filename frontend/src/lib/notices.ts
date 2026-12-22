import { useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { Announcement, AppNotification } from '../api/types'

/** The bảng tin and the student's own notifications; shared by the bell and the page, so the count always agrees. */
export function useNotices() {
  const announcements = useQuery({
    queryKey: ['me', 'announcements'], queryFn: () => api<Announcement[]>('/me/announcements'), refetchInterval: 60_000,
  })
  const notifications = useQuery({
    queryKey: ['me', 'notifications'], queryFn: () => api<AppNotification[]>('/me/notifications'), refetchInterval: 60_000,
  })
  const unread = [...(announcements.data ?? []), ...(notifications.data ?? [])].filter((n) => !n.read).length
  return { announcements, notifications, unread }
}
