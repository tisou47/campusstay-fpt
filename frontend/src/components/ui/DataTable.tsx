import { Grid, Table, type TableProps } from 'antd'

/**
 * DESIGN.md 6, lát 28: every staff table. From 768px it fits its box (ellipsis columns cut long text with "…" and show
 * it on hover); below 768px it scrolls inside its box so the page itself never scrolls sideways (spec gđ2 5.3).
 */
export function DataTable<T extends object>(props: TableProps<T>) {
  const { md } = Grid.useBreakpoint()
  return <Table<T> size="middle" {...props} className={['cs-table', props.className].filter(Boolean).join(' ')} scroll={md ? props.scroll : { x: 'max-content', ...props.scroll }} />
}
