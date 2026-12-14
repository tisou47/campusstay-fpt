// Đọc file Markdown của một report và chuẩn bị cho pandoc.

const MARKER = /\[\[(TEAM:[^\]]*|PENDING[^\]]*)\]\]/g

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

/** Gỡ ghi chú, tô vàng chỗ đánh dấu, đánh số hình và bảng. `counters` được cập nhật để R7 đánh số xuyên suốt. */
export function toPandoc(body, counters) {
  return body
    .replace(/\r\n/g, '\n')
    .replace(/[ \t]*<!--[\s\S]*?-->[ \t]*\n?/g, '')
    .replace(MARKER, (_, inner) => `[\\[\\[${inner}\\]\\]]{custom-style="Marker"}`)
    .replace(/^!\[([^\]]*)\]\(/gm, (_, cap) => `![Figure ${++counters.fig}. ${cap}](`)
    .replace(/^Table: /gm, () => `Table: Table ${++counters.tab}. `)
}
