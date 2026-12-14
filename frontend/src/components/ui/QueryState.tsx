import type { UseQueryResult } from '@tanstack/react-query'
import { Alert, Button, Empty, Skeleton } from 'antd'
import type { ReactNode } from 'react'

interface Props<T> {
  query: UseQueryResult<T>
  /** Grey shapes of what is coming; defaults to three lines. */
  skeleton?: ReactNode
  isEmpty?: (data: T) => boolean
  /** One sentence on why it is empty (DESIGN.md 7). */
  empty?: string
  errorText?: string
  children: (data: T) => ReactNode
}

/** DESIGN.md 7: loading, empty and error, and never a made-up 0 in place of an error (lát 27, dòng 56, 62). */
export function QueryState<T>({ query, skeleton, isEmpty, empty, errorText, children }: Props<T>) {
  if (query.isError) return <LoadError text={errorText} onRetry={() => query.refetch()} retrying={query.isFetching} />
  if (query.data === undefined) return <>{skeleton ?? <Skeleton active title={false} paragraph={{ rows: 3 }} />}</>
  if (isEmpty?.(query.data)) return <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={empty} />
  return <>{children(query.data)}</>
}

export function LoadError({ text, onRetry, retrying }: { text?: string; onRetry: () => void; retrying?: boolean }) {
  return (
    <Alert type="error" showIcon role="alert" title={text ?? 'Không tải được dữ liệu.'}
      action={<Button size="small" loading={retrying} onClick={onRetry}>Thử lại</Button>} />
  )
}
