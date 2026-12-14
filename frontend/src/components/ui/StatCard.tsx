import type { UseQueryResult } from '@tanstack/react-query'
import { Card, Skeleton, Typography } from 'antd'
import type { ReactNode } from 'react'
import { QueryState } from './QueryState'

interface Props<T> {
  title: ReactNode
  query: UseQueryResult<T>
  value: (data: T) => ReactNode
  footer?: (data: T) => ReactNode
  errorText?: string
}

/** DESIGN.md 3, 6: one figure (26px, tabular digits) with its title and a line under it; loading and error handled. */
export function StatCard<T>({ title, query, value, footer, errorText }: Props<T>) {
  return (
    <Card style={{ height: '100%' }}>
      <Typography.Text type="secondary" style={{ fontSize: 13 }}>{title}</Typography.Text>
      <QueryState query={query} errorText={errorText}
        skeleton={<Skeleton active title={{ width: '50%' }} paragraph={{ rows: 1, width: '80%' }} />}>
        {(d) => (
          <>
            <div style={{ fontSize: 26, fontWeight: 700, lineHeight: 1.2, margin: '2px 0 4px', fontVariantNumeric: 'tabular-nums' }}>
              {value(d)}
            </div>
            {footer && <div style={{ fontSize: 13 }}>{footer(d)}</div>}
          </>
        )}
      </QueryState>
    </Card>
  )
}
