// Sinh hai workbook Report 5 từ mẫu v2: điền ô vào sheet của mẫu (giữ style, công thức), sinh sheet hàm cho workbook Unit Test.
// Mẫu dùng chuỗi inline (không có sharedStrings), nên chỉ cần sửa XML của từng sheet.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate'
import { FIXED_DATE } from './docx.mjs'

const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
const colNum = (c) => [...c].reduce((n, ch) => n * 26 + ch.charCodeAt(0) - 64, 0)
export const colName = (n) => (n > 26 ? colName(Math.floor((n - 1) / 26)) : '') + String.fromCharCode(65 + ((n - 1) % 26))
const split = (ref) => { const m = ref.match(/^([A-Z]+)(\d+)$/); return [m[1], +m[2]] }

/** CSV theo RFC 4180 (ngoặc kép, xuống dòng trong ô). Trả về mảng dòng, dòng đầu là tiêu đề. */
export function parseCsv(text) {
  const rows = [[]]
  let cell = '', q = false
  text = text.replace(/^﻿/, '').replace(/\r\n/g, '\n')
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (q) {
      if (ch === '"' && text[i + 1] === '"') { cell += '"'; i++ } else if (ch === '"') q = false; else cell += ch
    } else if (ch === '"') q = true
    else if (ch === ',') { rows.at(-1).push(cell); cell = '' }
    else if (ch === '\n') { rows.at(-1).push(cell); cell = ''; rows.push([]) }
    else cell += ch
  }
  if (q) throw new Error('CSV: thiếu dấu " đóng')
  if (cell !== '' || rows.at(-1).length) rows.at(-1).push(cell)
  return rows.filter((r) => r.length && !(r.length === 1 && r[0] === ''))
}

/** Một ô: chuỗi thành inlineStr, số thành số; giữ style `s` cũ trừ khi truyền style mới. */
function cellXml(ref, value, s) {
  const st = s != null ? ` s="${s}"` : ''
  if (value === '' || value == null) return `<c r="${ref}"${st}/>`
  if (typeof value === 'number') return `<c r="${ref}"${st} t="n"><v>${value}</v></c>`
  if (typeof value === 'object' && value.f) return `<c r="${ref}"${st}><f>${esc(value.f)}</f><v></v></c>`
  return `<c r="${ref}"${st} t="inlineStr"><is><t xml:space="preserve">${esc(value)}</t></is></c>`
}

const CELL = /<c r="([A-Z]+\d+)"([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g
const ROW = /<row r="(\d+)"([^>]*)>([\s\S]*?)<\/row>|<row r="(\d+)"([^>]*)\/>/g

/**
 * Điền ô: `cells` là { "A1": giá trị | { v, s } }. Ô có sẵn giữ style của mẫu; ô chưa có thì chèn đúng thứ tự cột,
 * hàng chưa có thì chèn đúng thứ tự hàng. Giá trị rỗng xóa nội dung, giữ style.
 */
export function setCells(xml, cells) {
  const byRow = {}
  for (const [ref, val] of Object.entries(cells)) {
    const [c, r] = split(ref)
    const obj = val !== null && typeof val === 'object' && !val.f
    ;(byRow[r] ??= []).push({ ref, c, v: obj ? val.v : val, s: obj ? val.s : undefined, keep: obj && !('v' in val) })
  }
  const at = xml.indexOf('<sheetData>') + '<sheetData>'.length
  const end = xml.indexOf('</sheetData>')
  const rows = new Map()
  for (const m of xml.slice(at, end).matchAll(ROW)) {
    const r = +(m[1] ?? m[4])
    rows.set(r, { attrs: m[2] ?? m[5], cells: [...(m[3] ?? '').matchAll(CELL)].map((c) => ({ ref: c[1], attrs: c[2], xml: c[0] })) })
  }
  for (const [r, list] of Object.entries(byRow)) {
    const row = rows.get(+r) ?? { attrs: '', cells: [] }
    for (const { ref, v, s, keep } of list) {
      const i = row.cells.findIndex((c) => c.ref === ref)
      const old = i >= 0 ? row.cells[i].attrs.match(/s="(\d+)"/)?.[1] : undefined
      // { s } không có v: chỉ đổi style, giữ nội dung (công thức của mẫu).
      const xmlC = keep && i >= 0 ? row.cells[i].xml.replace(/^<c r="[A-Z]+\d+"( s="\d+")?/, `<c r="${ref}" s="${s}"`) : cellXml(ref, keep ? '' : v, s ?? old)
      if (i >= 0) row.cells[i] = { ref, xml: xmlC, attrs: '' }
      else row.cells.push({ ref, xml: xmlC, attrs: '' })
    }
    row.cells.sort((a, b) => colNum(split(a.ref)[0]) - colNum(split(b.ref)[0]))
    rows.set(+r, row)
  }
  const body = [...rows.entries()].sort((a, b) => a[0] - b[0])
    .map(([r, row]) => `<row r="${r}"${row.attrs}>${row.cells.map((c) => c.xml).join('')}</row>`).join('')
  return xml.slice(0, at) + body + xml.slice(end)
}

/** Xóa giá trị (không phải công thức) trong vùng: hàng r0..r1, cột c0..c1. Dùng để bỏ dữ liệu mẫu. */
export function clearValues(xml, r0, r1, c0, c1) {
  return xml.replace(CELL, (all, ref, attrs, inner) => {
    const [c, r] = split(ref)
    if (r < r0 || r > r1 || colNum(c) < colNum(c0) || colNum(c) > colNum(c1) || /<f>/.test(inner ?? '')) return all
    return `<c r="${ref}"${attrs.replace(/\s*t="[^"]*"/, '')}/>`
  })
}

/** Dời các hàng từ `from` trở xuống `delta` hàng, sửa cả tham chiếu trong công thức và vùng gộp ô. */
export function shiftRows(xml, from, delta) {
  const ref = (s) => s.replace(/(\$?)([A-Z]{1,3})(\$?)(\d+)(?![\d(])/g, (m, d1, c, d2, r) => (+r >= from ? `${d1}${c}${d2}${+r + delta}` : m))
  return xml
    .replace(/<row r="(\d+)"/g, (m, r) => (+r >= from ? `<row r="${+r + delta}"` : m))
    .replace(/<c r="([A-Z]+)(\d+)"/g, (m, c, r) => (+r >= from ? `<c r="${c}${+r + delta}"` : m))
    .replace(/<f>([\s\S]*?)<\/f>/g, (m, f) => `<f>${ref(f)}</f>`)
    .replace(/<mergeCell ref="([^"]+)"/g, (m, r) => `<mergeCell ref="${ref(r)}"`)
}

/** Ghi zip cố định: thứ tự tên, mtime, mức nén không đổi giữa các lần chạy. */
function writeZip(files, outPath) {
  const names = Object.keys(files).sort((a, b) => (a === '[Content_Types].xml' ? -1 : b === '[Content_Types].xml' ? 1 : a < b ? -1 : 1))
  writeFileSync(outPath, zipSync(Object.fromEntries(names.map((n) => [n, [files[n], { mtime: FIXED_DATE }]])), { level: 6 }))
}

const sheetPaths = (files) => {
  const wb = strFromU8(files['xl/workbook.xml'])
  const rels = strFromU8(files['xl/_rels/workbook.xml.rels'])
  return Object.fromEntries([...wb.matchAll(/<sheet [^>]*name="([^"]+)"[^>]*r:id="([^"]+)"/g)].map(([, name, id]) => {
    const target = rels.match(new RegExp(`<Relationship [^>]*Target="/?(?:xl/)?([^"]+)"[^>]*Id="${id}"|<Relationship [^>]*Id="${id}"[^>]*Target="/?(?:xl/)?([^"]+)"`))
    return [name.replace(/&amp;/g, '&'), 'xl/' + (target[1] ?? target[2])]
  }))
}

/** Dòng bảng: mỗi dòng dữ liệu thành các ô từ `startRow`, cột theo thứ tự `cols` (chữ cột, '' là bỏ qua). */
export function tableCells(rows, startRow, cols, style) {
  const cells = {}
  rows.forEach((row, i) => cols.forEach((c, k) => {
    if (!c) return
    const raw = row[k] ?? ''
    const v = /^-?\d+$/.test(raw) ? Number(raw) : raw
    cells[`${c}${startRow + i}`] = typeof style === 'function' ? { v, s: style(row, c) } : style != null ? { v, s: style } : v
  }))
  return cells
}

function checkNoMarker(files, outPath) {
  for (const [name, data] of Object.entries(files)) {
    if (!name.endsWith('.xml')) continue
    const x = strFromU8(data)
    if (x.includes('[[')) throw new Error(`${outPath}: còn chỗ đánh dấu [[ trong ${name}`)
    // Chỗ trống của mẫu dạng <Project Name> phải được điền hoặc xóa.
    const left = x.match(/<t[^>]*>[^<]*&lt;[A-Za-z][^<]*&gt;/)
    if (left) throw new Error(`${outPath}: còn chỗ trống của mẫu trong ${name}: ${left[0].replace(/<t[^>]*>/, '')}`)
  }
}

/**
 * Workbook Test Cases: `sheets` là { tên sheet: { clear: [[r0, r1, c0, c1]...], cells } }.
 * Số dòng tối đa theo vùng công thức của mẫu: báo lỗi khi dữ liệu vượt.
 */
export function renderFilled({ templatePath, outPath, sheets }) {
  const files = unzipSync(new Uint8Array(readFileSync(templatePath)))
  const paths = sheetPaths(files)
  for (const [name, { clear = [], cells }] of Object.entries(sheets)) {
    if (!paths[name]) throw new Error(`${templatePath}: không có sheet ${name}`)
    let xml = strFromU8(files[paths[name]])
    for (const [r0, r1, c0, c1] of clear) xml = clearValues(xml, r0, r1, c0, c1)
    files[paths[name]] = strToU8(setCells(xml, cells))
  }
  checkNoMarker(files, outPath)
  writeZip(files, outPath)
}

const RESULT_ROWS = ['Type (N: Normal, A: Abnormal, B: Boundary)', 'Passed/Failed', 'Executed Date', 'Defect ID', 'TC ID (if counted)']

/**
 * Sheet một hàm, dựng theo bố cục sheet "Function1" của mẫu: phần đầu (hàng 2–10) giữ nguyên, phần điều kiện và
 * xác nhận theo dữ liệu, 5 hàng kết quả ở cuối. `fn.cases` tối đa 15 (cột F–T của mẫu).
 */
export function functionSheet(tpl, fn) {
  const n = fn.cases.length
  if (n < 1 || n > 15) throw new Error(`${fn.code}: cần 1 đến 15 case, có ${n}`)
  const head = tpl.slice(0, tpl.indexOf('<row r="11"'))
  const tail = tpl.slice(tpl.indexOf('</sheetData>'))
  const cols = Array.from({ length: 20 }, (_, i) => colName(i + 1))
  const row = (r, cells, attrs = '') => `<row r="${r}"${attrs}>${cols.map((c) => cellXml(`${c}${r}`, cells[c] ?? '', cells[`s${c}`] ?? cells.s)).join('')}</row>`
  const body = []
  let r = 11
  const section = (title, groups) => groups.forEach((g, gi) => {
    body.push(row(r++, { A: gi === 0 ? title : '', B: g.label, sA: gi === 0 ? 16 : 17, sB: 16, s: 17 }))
    for (const val of g.values) {
      const marks = {}
      for (const k of val.o) {
        if (k < 1 || k > n) throw new Error(`${fn.code}: "${val.v}" đánh dấu case ${k}, chỉ có ${n}`)
        marks[cols[4 + k]] = 'O'; marks[`s${cols[4 + k]}`] = 14
      }
      body.push(row(r++, { D: val.v, s: 6, ...marks }))
    }
  })
  section('Condition', fn.conditions)
  section('Confirm', fn.confirms)
  const res = r
  const field = ['type', 'result', 'date', 'defect', 'tc']
  RESULT_ROWS.forEach((label, i) => {
    const cells = { A: i === 0 ? 'Result' : '', B: label, sA: i === 0 ? 11 : 18, sB: 11, s: 18 }
    fn.cases.forEach((c, k) => { cells[cols[5 + k]] = c[field[i]] ?? ''; if (i < 2) cells[`s${cols[5 + k]}`] = 19 })
    body.push(row(r++, cells, i >= 2 ? ' ht="30" customHeight="1"' : ''))
  })
  let xml = head + body.join('') + tail.replace(/<mergeCell ref="B4[5-9]:E4[5-9]"\/>/g, '')
  // Phần đầu: tên, người, file test, yêu cầu; công thức đếm trỏ tới hàng kết quả mới.
  xml = setCells(xml, {
    C2: fn.code, K2: fn.name, C3: fn.createdBy, K3: fn.executedBy, C4: fn.covers, C5: fn.file, C6: fn.requirement,
    A8: { f: `COUNTIF($F$${res + 1}:$T$${res + 1},"P")` }, C8: { f: `COUNTIF($F$${res + 1}:$T$${res + 1},"F")` },
    K8: { f: `COUNTIF($F$${res}:$T$${res},"N")` }, L8: { f: `COUNTIF($F$${res}:$T$${res},"A")` },
    M8: { f: `COUNTIF($F$${res}:$T$${res},"B")` }, N8: { f: `COUNTA($F$${res}:$T$${res})` },
  })
  const merges = RESULT_ROWS.map((_, i) => `<mergeCell ref="B${res + i}:E${res + i}"/>`).join('')
  return xml
    .replace(/<dimension ref="[^"]+"\/>/, `<dimension ref="A2:T${r - 1}"/>`)
    .replace(/<mergeCells count="\d+">([\s\S]*?)<\/mergeCells>/, (_, m) => {
      const all = m + merges
      return `<mergeCells count="${(all.match(/<mergeCell /g) || []).length}">${all}</mergeCells>`
    })
    .replace(/sqref="F11:T44"/, `sqref="F11:T${res - 1}"`)
    .replace(/sqref="F45:T45"/g, `sqref="F${res}:T${res}"`)
    .replace(/sqref="F46:T46"/g, `sqref="F${res + 1}:T${res + 1}"`)
}

/**
 * Workbook Unit Test: Cover điền ô; mỗi hàm một sheet (thay Function1, Function2 của mẫu), một dòng ở Functions
 * (có link tới sheet) và một dòng ở Statistics. Sheet Guideline và Example giữ nguyên.
 */
export function renderUnitTest({ templatePath, outPath, cover, functionsCells, statisticsCells, functions }) {
  const files = unzipSync(new Uint8Array(readFileSync(templatePath)))
  const paths = sheetPaths(files)
  const tplFn = strFromU8(files[paths.Function1])
  for (const p of [paths.Function1, paths.Function2]) delete files[p]
  const sheetFile = (i) => `xl/worksheets/fn${String(i + 1).padStart(2, '0')}.xml`
  functions.forEach((fn, i) => { files[sheetFile(i)] = strToU8(functionSheet(tplFn, fn)) })

  files[paths.Cover] = strToU8(setCells(strFromU8(files[paths.Cover]), cover))

  // Functions: dòng 10 trở đi, mỗi hàm một dòng; cột F là link tới sheet.
  let fx = strFromU8(files[paths.Functions]).replace(/<row r="1[01]"[^>]*>[\s\S]*?<\/row>/g, '')
  const fcells = { ...functionsCells }
  functions.forEach((fn, i) => {
    const r = 10 + i, q = `'${fn.code}'`
    Object.assign(fcells, {
      [`A${r}`]: { v: i + 1, s: 6 }, [`B${r}`]: { v: { f: `${q}!C4` }, s: 6 }, [`C${r}`]: { v: fn.cls, s: 6 },
      [`D${r}`]: { v: { f: `${q}!K2` }, s: 6 }, [`E${r}`]: { v: { f: `${q}!C2` }, s: 6 }, [`F${r}`]: { v: fn.code, s: 8 },
      [`G${r}`]: { v: fn.description ?? '', s: 6 }, [`H${r}`]: { v: fn.precondition ?? '', s: 6 },
    })
  })
  fx = setCells(fx, fcells)
  const links = functions.map((fn, i) => `<hyperlink xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" ref="F${10 + i}" r:id="rId${i + 1}"/>`).join('')
  fx = fx.replace(/<hyperlinks>[\s\S]*?<\/hyperlinks>/, `<hyperlinks>${links}</hyperlinks>`)
    .replace(/<dimension ref="[^"]+"\/>/, `<dimension ref="A2:H${9 + functions.length}"/>`)
  files[paths.Functions] = strToU8(fx)
  const fRels = paths.Functions.replace('worksheets/', 'worksheets/_rels/') + '.rels'
  files[fRels] = strToU8('<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
    functions.map((fn, i) => `<Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink" Target="#'${esc(fn.code)}'!A1" TargetMode="External" Id="rId${i + 1}"/>`).join('') +
    '</Relationships>')

  // Statistics: mẫu có 2 dòng hàm (11, 12) và một dòng trống (13); dời phần dưới cho đủ số hàm.
  let st = shiftRows(strFromU8(files[paths.Statistics]).replace(/<row r="1[12]"[^>]*>[\s\S]*?<\/row>/g, ''), 13, functions.length - 2)
  const scells = { ...statisticsCells }
  const cols = ['C', 'D', 'E', 'F', 'G', 'H', 'I'], src = ['A8', 'C8', 'F8', 'K8', 'L8', 'M8', 'N8']
  functions.forEach((fn, i) => {
    const r = 11 + i, q = `'${fn.code}'`
    scells[`A${r}`] = { v: i + 1, s: 6 }
    scells[`B${r}`] = { v: { f: `${q}!C2` }, s: 6 }
    cols.forEach((c, k) => { scells[`${c}${r}`] = { v: { f: `${q}!${src[k]}` }, s: 6 } })
  })
  files[paths.Statistics] = strToU8(setCells(st, scells))

  // workbook.xml, quan hệ và Content_Types: Function1, Function2 thay bằng các sheet hàm, trước Example.
  let wb = strFromU8(files['xl/workbook.xml'])
  let rels = strFromU8(files['xl/_rels/workbook.xml.rels'])
  let ct = strFromU8(files['[Content_Types].xml'])
  const sheetTag = (name) => wb.match(new RegExp(`<sheet [^>]*name="${name}"[^>]*/>`))[0]
  const ridOf = (tag) => tag.match(/r:id="([^"]+)"/)[1]
  for (const name of ['Function1', 'Function2']) {
    const tag = sheetTag(name), id = ridOf(tag)
    wb = wb.replace(tag, '')
    rels = rels.replace(new RegExp(`<Relationship [^>]*Id="${id}"[^>]*/>`), '')
    ct = ct.replace(new RegExp(`<Override [^>]*PartName="/${paths[name]}"[^>]*/>`), '')
  }
  const maxId = Math.max(...[...wb.matchAll(/sheetId="(\d+)"/g)].map((m) => +m[1]))
  const ns = 'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"'
  const newSheets = functions.map((fn, i) => `<sheet ${ns} name="${esc(fn.code)}" sheetId="${maxId + i + 1}" state="visible" r:id="rIdF${i + 1}"/>`).join('')
  wb = wb.replace(sheetTag('Example'), (t) => newSheets + t)
  rels = rels.replace('</Relationships>', functions.map((_, i) =>
    `<Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="/${sheetFile(i)}" Id="rIdF${i + 1}"/>`).join('') + '</Relationships>')
  ct = ct.replace('</Types>', functions.map((_, i) =>
    `<Override PartName="/${sheetFile(i)}" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`).join('') + '</Types>')
  files['xl/workbook.xml'] = strToU8(wb)
  files['xl/_rels/workbook.xml.rels'] = strToU8(rels)
  files['[Content_Types].xml'] = strToU8(ct)

  checkNoMarker(files, outPath)
  writeZip(files, outPath)
}

const TC_COLS = [...'ABCDEFGHIJKLMNOPQRSTUVW', 'Y', 'Z']
const csvRows = (dir, file) => parseCsv(readFileSync(join(dir, file), 'utf8')).slice(1)

/** Hai workbook R5 từ `du-lieu/`: CSV cho các bảng, JSON cho ô lẻ. Trả về đường dẫn file sinh ra. */
export function renderR5Workbooks({ duLieu, mau, out }) {
  mkdirSync(out, { recursive: true })
  const tc = JSON.parse(readFileSync(join(duLieu, 'r5-test-cases.json'), 'utf8'))
  const commit = csvRows(duLieu, 'r5-commitment.csv')
  const cases = csvRows(duLieu, 'r5-test-cases.csv')
  const demo = csvRows(duLieu, 'r5-demo-scenarios.csv')
  const runs = csvRows(duLieu, 'r5-test-runs.csv')
  // Vùng công thức của mẫu: Commitment hàng 12–111, Test Cases 6–305, Demo Scenarios 6–65.
  for (const [name, rows, max] of [['r5-commitment.csv', commit, 100], ['r5-test-cases.csv', cases, 300], ['r5-demo-scenarios.csv', demo, 60]]) {
    if (rows.length > max) throw new Error(`${name}: ${rows.length} dòng, mẫu chỉ có công thức cho ${max}`)
  }
  const isHead = (row) => !row[0].startsWith('TC-')
  const tcCells = tableCells(cases, 6, TC_COLS, (row) => (isHead(row) ? 9 : 6))
  cases.forEach((row, i) => { tcCells[`X${6 + i}`] = { s: isHead(row) ? 10 : 6 } })
  const comCells = tableCells(commit, 12, ['A', 'B', 'C', 'D', 'E'], 6)
  commit.forEach((_, i) => { for (const c of 'FGHIJKLMN') comCells[`${c}${12 + i}`] = { s: 6 } })

  const tcOut = join(out, 'SEP490_Report5_Test_Cases.xlsx')
  renderFilled({
    templatePath: join(mau, 'SEP490_Report5_Test_Cases_v2.xlsx'), outPath: tcOut, sheets: {
      Cover: { cells: tc.cover },
      Commitment: { clear: [[12, 111, 'A', 'E']], cells: { ...comCells, ...tc.commitment } },
      'Test Cases': { clear: [[6, 305, 'A', 'W'], [6, 305, 'Y', 'Z']], cells: tcCells },
      'Demo Scenarios': { clear: [[6, 65, 'A', 'J']], cells: tableCells(demo, 6, [...'ABCDEFGHIJ'], 6) },
      'Test Runs': { clear: [[6, 60, 'A', 'K']], cells: { ...tableCells(runs, 6, [...'ABCDEFGHIJK'], 6), ...tc.testRuns } },
      'Test Statistics': { clear: [[76, 80, 'B', 'B']], cells: tc.statistics },
    },
  })

  const ut = JSON.parse(readFileSync(join(duLieu, 'r5-unit-test.json'), 'utf8'))
  const utOut = join(out, 'SEP490_Report5_Unit_Test.xlsx')
  renderUnitTest({ templatePath: join(mau, 'SEP490_Report5_Unit_Test_v2.xlsx'), outPath: utOut, ...ut })
  return [tcOut, utOut]
}
