// Ghép R7 (thiết kế lát 20 mục 5.3): phần riêng của R7 + bản cuối R1–R6 theo chương I, II, III, V, VI, VII.
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { parseReport, toPandoc } from './markdown.mjs'

export const R7_FILE = 'r7-final-report.md'

/** Bảng đầu tiên có cột Term trong mục 1 của R3: bảng thuật ngữ hợp nhất. */
function glossary(r3Body) {
  const sec = r3Body.split(/^## /m).find((s) => s.startsWith('1. '))
  if (!sec) return ''
  const m = sec.match(/^\|\s*Term\s*\|[^\n]*\n(?:\|[^\n]*\n?)+/m)
  return m ? m[0].trim() : ''
}

export function assembleR7(hoSo, reports) {
  const r7 = parseReport(readFileSync(join(hoSo, R7_FILE), 'utf8'))
  const warnings = []
  const chapters = []
  let terms = ''
  for (const r of reports) {
    const path = join(hoSo, r.file)
    if (!existsSync(path)) { warnings.push(`R${r.n} chưa viết, bỏ qua chương ${r.roman}`); continue }
    const { body } = parseReport(readFileSync(path, 'utf8'))
    if (r.n === 3) terms = glossary(body)
    chapters.push(`# ${r.roman}. ${r.r7Title}\n\n${body.trim()}\n`)
  }
  const [front, tail = ''] = r7.body.split(/^(?=# VIII\. )/m)
  const head = front.replace('<!-- definitions -->', terms ? terms + '\n\nTable: Definitions and acronyms (from Report 3 section 1).' : '[[PENDING lát 20e]]')
  const counters = { fig: 0, tab: 0 }
  const markdown = toPandoc([head.trim(), ...chapters, tail.trim()].join('\n\n') + '\n', counters)
  return { markdown, warnings, meta: r7.meta }
}
