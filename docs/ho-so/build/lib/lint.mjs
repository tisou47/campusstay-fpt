// Kiểm truy vết Report 3: mã BR khớp quy-tac.md, mục 9 đủ BR, FR Must có UC và Given, UI có FR, mã được dẫn đều có định nghĩa.

const rows = (text, prefix) => text.split('\n').filter((l) => l.startsWith(`| ${prefix}-`)).map((l) => l.split('|').map((c) => c.trim()).slice(1, -1))

function section(md, n) {
  const start = md.search(new RegExp(`^## ${n}\\.`, 'm'))
  if (start < 0) return ''
  const rest = md.slice(start + 1)
  const end = rest.search(/^## \d+\./m)
  return end < 0 ? rest : rest.slice(0, end)
}

export function lintR3(md, quyTac) {
  const errors = []
  const text = md.replace(/<!--[\s\S]*?-->/g, '')
  const rules = new Set(rows(quyTac, 'BR').map((r) => r[0]))
  const s3 = new Set(rows(section(text, 3), 'BR').map((r) => r[0]))
  for (const id of rules) if (!s3.has(id)) errors.push(`${id} có trong quy-tac.md mà thiếu ở mục 3`)
  for (const id of s3) if (!rules.has(id)) errors.push(`${id} ở mục 3 không có trong quy-tac.md`)
  const s9 = new Set(rows(section(text, 9), 'BR').map((r) => r[0]))
  for (const id of rules) if (!s9.has(id)) errors.push(`${id} thiếu ở mục 9 (truy vết)`)

  for (const [id, , , uc, , priority, accept] of rows(text, 'FR')) {
    if (priority !== 'Must') continue
    if (!/UC-\d+/.test(uc ?? '')) errors.push(`${id} (Must) không có UC`)
    if (!/Given/.test(accept ?? '')) errors.push(`${id} (Must) thiếu tiêu chí Given/When/Then`)
  }
  for (const r of rows(section(text, 5), 'UI')) if (!/FR-\d+/.test(r.at(-1))) errors.push(`${r[0]} không gắn FR nào`)

  const defined = new Set(['FR', 'UC', 'UI'].flatMap((p) => rows(text, p).map((r) => r[0])))
  const used = new Set(text.match(/\b(?:FR|UC|UI)-\d{2}\b/g) ?? [])
  for (const id of used) if (!defined.has(id)) errors.push(`${id} được dẫn mà không có định nghĩa`)
  return errors
}
