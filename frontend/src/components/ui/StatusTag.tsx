import { Tag } from 'antd'
import type { ReactNode } from 'react'
import { colors } from '../../theme'

export type Tone = 'success' | 'warning' | 'error' | 'info' | 'neutral'

const TONE: Record<Tone, { color: string; background: string }> = {
  success: { color: colors.success, background: colors.successBg },
  warning: { color: colors.warning, background: colors.warningBg },
  error: { color: colors.error, background: colors.errorBg },
  info: { color: colors.info, background: colors.infoBg },
  neutral: { color: colors.neutral, background: colors.neutralBg },
}

/** DESIGN.md 2: dark text on a light tint of the same hue; every pair passes WCAG AA. The text carries the meaning. */
export function StatusTag({ tone, children }: { tone: Tone; children: ReactNode }) {
  return <Tag bordered={false} style={{ ...TONE[tone], fontWeight: 500 }}>{children}</Tag>
}

const COLOR_TONE: Record<string, Tone> = {
  green: 'success', gold: 'warning', orange: 'warning', volcano: 'warning',
  red: 'error', magenta: 'error', blue: 'info', purple: 'info',
}
/** The status maps in api/types.ts still name antd preset colours; this reads them as DESIGN.md 2 tones. */
export function toneFor(color?: string): Tone {
  return (color && COLOR_TONE[color]) || 'neutral'
}
