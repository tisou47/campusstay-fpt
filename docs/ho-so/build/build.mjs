// Sinh hồ sơ SEP490: `npm run build`. Xem README.md.
import { existsSync, mkdirSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { toolPaths } from './tools.mjs'
import { checkTeamList, parseReport, scanMarkers, toPandoc } from './lib/markdown.mjs'
import { renderDocx } from './lib/docx.mjs'
import { assembleR7, R7_FILE } from './lib/r7.mjs'
import { renderDiagrams } from './lib/diagrams.mjs'
import { lintR3 } from './lib/lint.mjs'
import { renderR5Workbooks } from './lib/xlsx.mjs'

export const REPORTS = [
  { n: 1, file: 'r1-project-introduction.md', tpl: 'SEP490_Report1_Project_Introduction_v2.docx', roman: 'I', r7Title: 'Project Introduction' },
  { n: 2, file: 'r2-project-management-plan.md', tpl: 'SEP490_Report2_Project_Management_Plan_v2.docx', roman: 'II', r7Title: 'Project Management Plan' },
  { n: 3, file: 'r3-software-requirement-specification.md', tpl: 'SEP490_Report3_Software_Requirement_Specification_v2.docx', roman: 'III', r7Title: 'Software Requirement Specification' },
  { n: 4, file: 'r4-software-design-document.md', tpl: 'SEP490_Report4_Software_Design_Document_v2.docx', roman: 'V', r7Title: 'Software Design Description' },
  { n: 5, file: 'r5-test-documentation.md', tpl: 'SEP490_Report5_Test_Documentation_v2.docx', roman: 'VI', r7Title: 'Software Testing Documentation' },
  { n: 6, file: 'r6-software-user-guides.md', tpl: 'SEP490_Report6_Software_User_Guides_v2.docx', roman: 'VII', r7Title: 'Release Package & User Guides' },
]

export async function build({ hoSo, mau, out, diagrams, quiet = false }) {
  const { pandoc } = toolPaths()
  const log = quiet ? () => {} : console.log
  if (diagrams && existsSync(diagrams)) {
    const d = renderDiagrams(diagrams)
    log(`Sơ đồ: render ${d.rendered.length}, giữ nguyên ${d.skipped.length}`)
  }
  const present = REPORTS.filter((r) => existsSync(join(hoSo, r.file)))
    .map((r) => ({ ...r, text: readFileSync(join(hoSo, r.file), 'utf8') }))

  const r7Path = join(hoSo, R7_FILE)
  const scanned = [...present, ...(existsSync(r7Path) ? [{ n: 7, file: R7_FILE, text: readFileSync(r7Path, 'utf8') }] : [])]

  const listText = readFileSync(join(hoSo, 'CAN-NHOM-DIEN.md'), 'utf8')
  const perReport = {}
  const errors = []
  for (const r of scanned) {
    const m = scanMarkers(r.text, r.file)
    perReport[`R${r.n}`] = { team: m.team.length, pending: m.pending.map((p) => p.slice) }
    errors.push(...checkTeamList(m.team, listText))
  }
  if (errors.length) throw new Error('Chỗ [[TEAM]] chưa có trong CAN-NHOM-DIEN.md:\n' + errors.join('\n'))

  // Kiểm truy vết R3 khi có quy tắc nghiệp vụ cạnh thư mục hồ sơ (bộ test dùng thư mục tạm, không có).
  const quyTacPath = join(hoSo, '..', 'nghiep-vu', 'quy-tac.md')
  const r3 = present.find((r) => r.n === 3)
  if (r3 && existsSync(quyTacPath)) {
    const lint = lintR3(r3.text, readFileSync(quyTacPath, 'utf8'))
    if (lint.length) throw new Error('Report 3 chưa khớp truy vết:\n' + lint.join('\n'))
  }

  mkdirSync(out, { recursive: true })
  const outputs = []
  for (const r of present) {
    const { meta, changes, body } = parseReport(r.text)
    const outPath = join(out, r.tpl.replace('_v2', ''))
    renderDocx({ pandoc, templatePath: join(mau, r.tpl), cutAfterHeading1: 2, meta, changes,
      markdown: toPandoc(body, { fig: 0, tab: 0 }), outPath, resourcePath: hoSo })
    outputs.push(outPath)
    log(`Đã sinh ${outPath}`)
  }

  // Hai workbook R5 khi có dữ liệu (docs/ho-so/du-lieu/).
  const duLieu = join(hoSo, 'du-lieu')
  if (existsSync(join(duLieu, 'r5-test-cases.json'))) {
    for (const f of renderR5Workbooks({ duLieu, mau, out })) { outputs.push(f); log(`Đã sinh ${f}`) }
  }

  if (existsSync(r7Path)) {
    const { markdown, warnings, meta } = assembleR7(hoSo, REPORTS)
    for (const w of warnings) log('Cảnh báo: ' + w)
    const outPath = join(out, 'SEP490_Report7_Final_Project_Report.docx')
    renderDocx({ pandoc, templatePath: join(mau, 'SEP490_Report7_Final_Project_Report_v2.docx'), cutAfterHeading1: 0, meta,
      changes: [], markdown, outPath, resourcePath: hoSo })
    outputs.push(outPath)
    log(`Đã sinh ${outPath}`)
  }

  const counts = {
    team: Object.values(perReport).reduce((s, x) => s + x.team, 0),
    pending: Object.values(perReport).reduce((s, x) => s + x.pending.length, 0),
    perReport,
  }
  return { outputs, counts }
}

function printCounts(counts) {
  console.log('\nChỗ đánh dấu:')
  for (const [r, x] of Object.entries(counts.perReport)) {
    const bySlice = {}
    for (const s of x.pending) bySlice[s] = (bySlice[s] ?? 0) + 1
    console.log(`  ${r}: [[TEAM]] ${x.team}, [[PENDING]] ${x.pending.length}` +
      (x.pending.length ? ' (' + Object.entries(bySlice).map(([s, n]) => `lát ${s}: ${n}`).join(', ') + ')' : ''))
  }
  console.log(`  Tổng: [[TEAM]] ${counts.team}, [[PENDING]] ${counts.pending}`)
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const here = dirname(fileURLToPath(import.meta.url))
  const hoSo = join(here, '..')
  try {
    const res = await build({ hoSo, mau: join(hoSo, 'mau'), out: join(hoSo, 'xuat'), diagrams: join(hoSo, '..', 'diagrams') })
    printCounts(res.counts)
  } catch (e) {
    console.error(e.message)
    process.exit(1)
  }
}
