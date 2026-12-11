import { useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { Setting } from '../api/types'

/** DISPUTE_HOURS from the business settings (slice 13): how long the student has to accept a statement. */
export function useDisputeHours(): number {
  const { data } = useQuery({ queryKey: ['settings'], queryFn: () => api<Setting[]>('/admin/settings') })
  return Number(data?.find((s) => s.key === 'DISPUTE_HOURS')?.value ?? 72)
}
