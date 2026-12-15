import { test } from 'node:test'
import assert from 'node:assert/strict'
import { cpSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { strFromU8, unzipSync } from 'fflate'
import { clearValues, parseCsv, renderR5Workbooks, setCells, shiftRows } from '../lib/xlsx.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const mau = join(here, '..', '..', 'mau')
const fixture = join(here, 'fixtures', 'du-lieu')

function setup() {
  const dir = mkdtempSync(join(tmpdir(), 'hoso-xlsx-'))
  cpSync(fixture, join(dir, 'du-lieu'), { recursive: true })
  return dir
}
const render = (dir, out) => renderR5Workbooks({ duLieu: join(dir, 'du-lieu'), mau, out: join(dir, out) })
const unzip = (f) => unzipSync(new Uint8Array(readFileSync(f)))
const part = (files, name) => strFromU8(files[name])

test('csv: quotes, commas and newlines inside a cell', () => {
  assert.deepEqual(parseCsv('a,b\n"x, ""y""","1\n2"\n'), [['a', 'b'], ['x, "y"', '1\n2']])
})

test('setCells keeps the template style, inserts cells in column order and restyles formulas', () => {
  const xml = '<worksheet><sheetData><row r="2"><c r="B2" s="5" t="inlineStr"><is><t>old</t></is></c><c r="D2" s="6"><f>SUM(A1)</f><v></v></c></row></sheetData></worksheet>'
  const out = setCells(xml, { B2: 'new & <x>', A2: 7, D2: { s: 9 }, C4: { v: 'z', s: 3 } })
  assert.equal(out, '<worksheet><sheetData><row r="2"><c r="A2" t="n"><v>7</v></c>' +
    '<c r="B2" s="5" t="inlineStr"><is><t xml:space="preserve">new &amp; &lt;x&gt;</t></is></c><c r="D2" s="9"><f>SUM(A1)</f><v></v></c></row>' +
    '<row r="4"><c r="C4" s="3" t="inlineStr"><is><t xml:space="preserve">z</t></is></c></row></sheetData></worksheet>')
})

test('clearValues drops sample values but keeps formulas and styles', () => {
  const xml = '<row r="6"><c r="A6" s="9" t="inlineStr"><is><t>x</t></is></c><c r="X6" s="10"><f>IF(1,2)</f><v></v></c></row>'
  assert.equal(clearValues(xml, 6, 305, 'A', 'W'), '<row r="6"><c r="A6" s="9"/><c r="X6" s="10"><f>IF(1,2)</f><v></v></c></row>')
})

test('shiftRows moves rows below a line and the references to them', () => {
  const xml = '<row r="14"><c r="C14" s="9"><f>SUM(C11:C13)</f><v></v></c></row><row r="16"><c r="D16"><f>IFERROR((C14+D14)/I14,"")</f></c></row><mergeCell ref="B6:I6"/>'
  assert.equal(shiftRows(xml, 13, 3), '<row r="17"><c r="C17" s="9"><f>SUM(C11:C16)</f><v></v></c></row><row r="19"><c r="D19"><f>IFERROR((C17+D17)/I17,"")</f></c></row><mergeCell ref="B6:I6"/>')
})

test('two renders are byte-identical', () => {
  const dir = setup()
  const a = render(dir, 'a'), b = render(dir, 'b')
  assert.equal(a.length, 2)
  a.forEach((f, i) => assert.ok(readFileSync(f).equals(readFileSync(b[i])), f))
})

test('test cases workbook: data in the template rows, formulas and sample-free', () => {
  const dir = setup()
  const [tc] = render(dir, 'o')
  const f = unzip(tc)
  const com = part(f, 'xl/worksheets/sheet3.xml'), cases = part(f, 'xl/worksheets/sheet4.xml')
  assert.match(com, /<c r="A12" s="6" t="inlineStr"><is><t xml:space="preserve">F-01<\/t>/)
  assert.match(com, /<c r="F12" s="6"><f>IF\(\$A12="",""/)
  assert.ok(!com.includes('TR-02'), 'sample commitment rows are cleared')
  assert.match(cases, /<c r="A6" s="9" t="inlineStr"><is><t xml:space="preserve">F-01 Sign in/)
  assert.match(cases, /<c r="X6" s="10"><f>/)
  assert.match(cases, /<c r="A7" s="6" t="inlineStr"><is><t xml:space="preserve">TC-01</)
  assert.match(cases, /<c r="O7" s="6" t="inlineStr"><is><t xml:space="preserve">Passed</)
  assert.ok(!cases.includes('Ex: A manager'), 'sample test cases are cleared')
  assert.match(part(f, 'xl/worksheets/sheet3.xml'), /<c r="D5" s="8" t="n"><v>3<\/v><\/c>/)
  assert.ok(part(f, 'xl/worksheets/sheet2.xml').includes('CampusStay'))
})

test('unit test workbook: one sheet per function between Statistics and Example', () => {
  const dir = setup()
  const [, ut] = render(dir, 'o')
  const f = unzip(ut)
  const wb = part(f, 'xl/workbook.xml')
  assert.deepEqual([...wb.matchAll(/name="([^"]+)" sheetId/g)].map((m) => m[1]), ['Guideline', 'Cover', 'Functions', 'Statistics', 'UT-01', 'Example'])
  assert.ok(!f['xl/worksheets/sheet5.xml'] && !f['xl/worksheets/sheet6.xml'])
  const fn = part(f, 'xl/worksheets/fn01.xml')
  // 2 groups of conditions (1 + 2 values) and 1 of confirmations (1 value): rows 11..17, results from row 18.
  assert.match(fn, /<c r="A8" s="14"><f>COUNTIF\(\$F\$19:\$T\$19,"P"\)<\/f>/)
  assert.match(fn, /<c r="N8" s="14"><f>COUNTA\(\$F\$18:\$T\$18\)<\/f>/)
  assert.match(fn, /<c r="G15" s="14" t="inlineStr"><is><t xml:space="preserve">O</)
  assert.match(fn, /<mergeCell ref="B22:E22"\/>/)
  assert.match(fn, /sqref="F19:T19"/)
  assert.match(part(f, 'xl/worksheets/sheet3.xml'), /<c r="B10" s="6"><f>'UT-01'!C4<\/f>/)
  assert.match(part(f, 'xl/worksheets/_rels/sheet3.xml.rels'), /Target="#'UT-01'!A1"/)
  const st = part(f, 'xl/worksheets/sheet4.xml')
  assert.match(st, /<c r="C11" s="6"><f>'UT-01'!A8<\/f>/)
  // One function: the sub total moves up from row 14 to row 13 and sums rows 11..12.
  assert.match(st, /<c r="C13" s="9"><f>SUM\(C11:C12\)<\/f>/)
  assert.match(st, /<c r="D15" s="10"><f>IFERROR\(\(C13\+D13\)\/I13,""\)<\/f>/)
  assert.ok(part(f, '[Content_Types].xml').includes('/xl/worksheets/fn01.xml'))
})

test('a marker or a template placeholder left in a workbook fails', () => {
  const dir = setup()
  const p = join(dir, 'du-lieu', 'r5-test-cases.csv')
  writeFileSync(p, readFileSync(p, 'utf8').replace('Sign in with OTP', 'Sign in [[PENDING lát 33]]'))
  assert.throws(() => render(dir, 'x'), /còn chỗ đánh dấu/)
  const dir2 = setup()
  const j = join(dir2, 'du-lieu', 'r5-test-cases.json')
  const data = JSON.parse(readFileSync(j, 'utf8'))
  delete data.cover.B4
  writeFileSync(j, JSON.stringify(data))
  assert.throws(() => render(dir2, 'x'), /chỗ trống của mẫu.*Project Name/)
})

test('more rows than the template formulas fails', () => {
  const dir = setup()
  const p = join(dir, 'du-lieu', 'r5-commitment.csv')
  writeFileSync(p, readFileSync(p, 'utf8') + Array.from({ length: 100 }, (_, i) => `NFR-${i},NFR,x,,y\n`).join(''))
  assert.throws(() => render(dir, 'x'), /r5-commitment.csv: 1\d\d dòng/)
})
