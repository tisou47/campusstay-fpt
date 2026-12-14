import { theme as antdTheme } from 'antd'
import { expect, test } from 'vitest'
import { theme } from './theme'

const lum = (hex: string) => {
  const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4))
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
const ratio = (a: string, b: string) => {
  const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p)
  return (x + 0.05) / (y + 0.05)
}
// The tokens antd actually uses after deriving the ones theme.ts leaves out.
const token = antdTheme.getDesignToken(theme)

test('vòng focus của nút, menu, ô nhập đạt 3:1 trên nền trắng (WCAG 1.4.11)', () => {
  expect(ratio(token.colorPrimaryBorder.toUpperCase(), '#FFFFFF')).toBeGreaterThanOrEqual(3)
})

test('link khi rê chuột vẫn đạt AA 4.5:1', () => {
  expect(ratio(token.colorLinkHover.toUpperCase(), '#FFFFFF')).toBeGreaterThanOrEqual(4.5)
})
