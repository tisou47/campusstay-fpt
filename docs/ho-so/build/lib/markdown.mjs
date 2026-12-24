// Đọc file Markdown của một report và chuẩn bị cho pandoc.
import { drawioUrl } from './drawio.mjs'

const MARKER = /`?\[\[(TEAM:[^\]]*|PENDING[^\]]*)\]\]`?/g

/** Tách khối `---` đầu file, bảng Record of Changes và phần thân. */
export function parseReport(text) {
  text = text.replace(/\r\n/g, '\n')
  const meta = {}
  const fm = text.match(/^---\n([\s\S]*?)\n---\n/)
  if (fm) {
    for (const line of fm[1].split('\n')) {
      const m = line.match(/^(\w+):\s*(.*)$/)
      if (m) meta[m[1]] = m[2].trim()
    }
    text = text.slice(fm[0].length)
  }
  const changes = []
  const roc = text.match(/^## Record of Changes\n([\s\S]*?)(?=^## |(?![\s\S]))/m)
  if (roc) {
    const rows = roc[1].split('\n').filter((l) => l.trim().startsWith('|'))
    for (const row of rows.slice(2)) changes.push(splitRow(row))
    text = text.replace(roc[0], '')
  }
  return { meta, changes, body: text.replace(/^\s+/, '') }
}

export function splitRow(row) {
  return row.trim().replace(/^\||\|$/g, '').split(/(?<!\\)\|/).map((c) => c.trim())
}

/** Mọi chỗ `[[TEAM: …]]` và `[[PENDING lát N]]`, kèm file và số dòng. */
export function scanMarkers(text, file) {
  const team = []
  const pending = []
  text.replace(/\r\n/g, '\n').split('\n').forEach((line, i) => {
    for (const m of line.matchAll(MARKER)) {
      const inner = m[1]
      if (inner.startsWith('TEAM:')) {
        const body = inner.slice(5).trim()
        const id = (body.match(/^(T\d+)\b/) || [])[1] || null
        team.push({ id, text: body, file, line: i + 1 })
      } else {
        pending.push({ slice: (inner.match(/(\d+[a-z]?)\s*$/) || [])[1] || inner, file, line: i + 1 })
      }
    }
  })
  return { team, pending }
}

/** Lỗi khi `[[TEAM]]` không có mã Txx hoặc mã không có dòng `| Txx |` trong CAN-NHOM-DIEN.md. */
export function checkTeamList(team, listText) {
  const ids = new Set([...listText.matchAll(/^\|\s*(T\d+)\s*\|/gm)].map((m) => m[1]))
  const errs = []
  for (const t of team) {
    if (!t.id) errs.push(`${t.file}:${t.line}: [[TEAM: ${t.text}]] thiếu mã Txx`)
    else if (!ids.has(t.id)) errs.push(`${t.file}:${t.line}: ${t.id} chưa có dòng trong CAN-NHOM-DIEN.md`)
  }
  return errs
}


const cells = (line) => line.trim().replace(/^\||\|$/g, '').split('|').map((c) => c.trim())

/** Bảng có dòng phân cách toàn `---`: đặt số gạch theo độ dài nội dung để pandoc chia độ rộng cột (cột mã hẹp, cột chữ rộng). */
function columnWidths(text) {
  const lines = text.split('\n')
  for (let i = 1; i < lines.length; i++) {
    if (!/^\|(\s*---\s*\|)+\s*$/.test(lines[i]) || !lines[i - 1].startsWith('|')) continue
    let end = i + 1
    while (end < lines.length && lines[end].startsWith('|')) end++
    const rows = [lines[i - 1], ...lines.slice(i + 1, end)].map(cells)
    // Ngang trang (16 cm, Tahoma 9pt) chứa khoảng 100 ký tự, mỗi cột mất chừng 2,5 cho lề ô.
    // Mỗi cột trước hết đủ chỗ cho từ dài nhất (mã như BR-HOAN-06 không bị ngắt); phần dư chia theo độ dài trung bình còn thiếu.
    const cols = rows[0].map((_, c) => {
      const col = rows.map((r) => r[c] ?? '')
      const min = Math.min(14, Math.max(...col.flatMap((v) => v.split(/\s+/).map((w) => w.length)))) + 2
      const avg = col.reduce((n, v) => n + v.length, 0) / col.length
      return { min, need: Math.max(0, avg - min) }
    })
    // Bảng ít cột còn dư chỗ: thêm 2 cho chữ hoa, chữ đậm (SE183752, Threshold). Bảng nhiều cột thì không, kẻo cột chữ dài bị bóp.
    if (cols.reduce((n, c) => n + c.min + 4.5, 0) <= 70) for (const c of cols) c.min += 2
    const extra = Math.max(0, 100 - 2.5 * cols.length - cols.reduce((n, c) => n + c.min, 0))
    const needs = cols.reduce((n, c) => n + c.need, 0)
    const widths = cols.map((c) => Math.max(3, Math.round(c.min + (needs ? extra * c.need / needs : extra / cols.length))))
    lines[i] = '|' + widths.map((w) => '-'.repeat(w)).join('|') + '|'
  }
  return lines.join('\n')
}

/** Dòng "Open in draw.io" dưới sơ đồ. Dùng trường HYPERLINK để không phải thêm quan hệ vào file Word. */
function drawioLink(path) {
  const url = drawioUrl(path)
  return url ? '\n\n```{=openxml}\n<w:p><w:pPr><w:pStyle w:val="CaptionNote"/></w:pPr>' +
    `<w:fldSimple w:instr=" HYPERLINK &quot;${url}&quot; "><w:r><w:rPr><w:color w:val="0563C1"/><w:u w:val="single"/></w:rPr><w:t>Open this diagram in draw.io</w:t></w:r></w:fldSimple></w:p>\n\`\`\`\n` : ''
}

/** Gỡ ghi chú, tô vàng chỗ đánh dấu, đánh số hình và bảng. `counters` được cập nhật để R7 đánh số xuyên suốt. */
export function toPandoc(body, counters) {
  // Ghi chú đứng riêng dòng mất cả dòng; ghi chú cuối đoạn giữ dấu xuống dòng để không dính đoạn sau.
  const text = body.replace(/\r\n/g, '\n')
    .replace(/^[ \t]*<!--[\s\S]*?-->[ \t]*\n?/gm, '')
    .replace(/[ \t]*<!--[\s\S]*?-->/g, '')
  return columnWidths(text)
    .replace(MARKER, (_, inner) => `[\\[\\[${inner}\\]\\]]{custom-style="Marker"}`)
    .replace(/^!\[([^\]]*)\]\(([^)\s]+)(.*)$/gm, (_, cap, path, rest) => `![Figure ${++counters.fig}. ${cap}](${path}${rest}${drawioLink(path)}`)
    .replace(/^Table: /gm, () => `Table: Table ${++counters.tab}. `)
}
