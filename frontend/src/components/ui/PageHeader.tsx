import { Flex, Typography } from 'antd'
import type { ReactNode } from 'react'

/** DESIGN.md 3, 6: the page's one h1 (22px, 700) and its buttons or filters on the right. */
export function PageHeader({ title, extra }: { title: ReactNode; extra?: ReactNode }) {
  return (
    <Flex justify="space-between" align="center" gap={12} wrap>
      <Typography.Title level={1} style={{ margin: 0, fontSize: 22, lineHeight: 1.3 }}>{title}</Typography.Title>
      {extra}
    </Flex>
  )
}
