import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { strFromU8, unzipSync } from 'fflate'
import { captionLists, captions, fillChanges, fillCover, fitImages, pageNumberFooter, templatePrefix } from '../lib/docx.mjs'

const drawing = (cx, cy) => `<w:drawing><wp:extent cx="${cx}" cy="${cy}"/><a:xfrm><a:off x="0" y="0"/><a:ext cx="${cx}" cy="${cy}"/></a:xfrm></w:drawing>`

test('an image taller than the page is scaled down keeping its shape', () => {
  const out = fitImages(drawing(3600000, 14400000)) // 10 cm × 40 cm
  assert.equal(out, drawing(1980000, 7920000)) // 22 cm high
})

test('an image that fits is left alone', () => {
  assert.equal(fitImages(drawing(3600000, 3600000)), drawing(3600000, 3600000))
})

test('pandoc extents written with a space before /> are scaled too', () => {
  const tall = '<w:drawing><wp:extent cx="3600000" cy="14400000" /><a:ext cx="3600000" cy="14400000" /></w:drawing>'
  assert.equal(fitImages(tall), '<w:drawing><wp:extent cx="1980000" cy="7920000" /><a:ext cx="1980000" cy="7920000" /></w:drawing>')
})

// Bìa của mẫu R7 thật: trang bìa khác hẳn R1–R6 nên có khóa riêng trong phần đầu r7-final-report.md.
const r7Cover = () => {
  const mau = join(dirname(fileURLToPath(import.meta.url)), '..', '..', 'mau', 'SEP490_Report7_Final_Project_Report_v2.docx')
  return templatePrefix(strFromU8(unzipSync(new Uint8Array(readFileSync(mau)))['word/document.xml']), 0)
}
const r7Meta = {
  project: 'Rooms & Beds <1>', group: 'G1', members: 'Lê A|SE1; Trần B|SE2', supervisor: 'Thân C', code: 'FA1',
  campus: 'Ho Chi Minh City', date: 'December 2026',
}
const textOf = (xml) => [...xml.matchAll(/<w:t(?: [^>]*)?>([^<]*)/g)].map((m) => m[1]).join('|')

test('fillCover fills the Report 7 cover', () => {
  const out = fillCover(r7Cover(), r7Meta)
  const text = textOf(out)
  for (const s of ['Rooms &amp; Beds &lt;1&gt;', 'G1', 'Lê A – SE1', 'Trần B – SE2', 'Thân C', 'FA1', '- Ho Chi Minh City, December 2026 -']) {
    assert.ok(text.includes(s), s)
  }
  assert.doesNotMatch(text, /Member name|RollNo|Student code|Project name|Group Name|Hanoi|month|Ext Supervisor/)
  for (const tag of ['w:p', 'w:tr', 'w:tc', 'w:tbl']) {
    assert.equal(out.match(new RegExp(`<${tag}(?: [^>]*[^/])?>`, 'g')).length, out.match(new RegExp(`</${tag}>`, 'g')).length, tag)
  }
})

test('fillCover stops when a Report 7 cover key is missing', () => {
  assert.throws(() => fillCover(r7Cover(), { ...r7Meta, supervisor: undefined }), /supervisor/)
})

test('a figure caption "Short title | sentence" keeps the title in the Caption paragraph and the sentence in a note below', () => {
  const p = (t) => `<w:p><w:pPr><w:pStyle w:val="ImageCaption" /></w:pPr><w:r><w:t xml:space="preserve">${t}</w:t></w:r></w:p>`
  const out = captions(p('Figure 1. Use cases | A student reaches every goal.') + p('Figure 2. No separator here.'))
  assert.match(out, /SEQ Figure[\s\S]*?\. Use cases<\/w:t><\/w:r><\/w:p><w:p><w:pPr><w:pStyle w:val="CaptionNote"\/><\/w:pPr><w:r><w:t xml:space="preserve">A student reaches every goal\.<\/w:t>/)
  assert.ok(!out.includes('|'))
  assert.equal(out.split('CaptionNote').length, 2)
})

test('List of Figures and List of Tables each start a new page', () => {
  const out = captionLists('<w:sdt></w:sdt>', ' SEQ Figure  SEQ Table ')
  assert.equal(out.split('<w:pageBreakBefore/>').length, 3)
})

test('Record of Changes: the date column is wide enough for dd/mm/yyyy and the table keeps its total width', () => {
  const cell = (w) => `<w:tc><w:tcPr><w:tcW w:w="${w}" w:type="dxa"/></w:tcPr><w:p><w:pPr><w:pStyle w:val="Bang0"/></w:pPr></w:p></w:tc>`
  const row = `<w:tr>${[990, 810, 1234, 5770].map(cell).join('')}</w:tr>`
  const prefix = `<w:p><w:r><w:t>Record of Changes</w:t></w:r></w:p><w:tbl><w:tblGrid><w:gridCol w:w="990"/><w:gridCol w:w="810"/><w:gridCol w:w="1234"/><w:gridCol w:w="5770"/></w:tblGrid>${row}${row}</w:tbl>`
  const out = fillChanges(prefix, [['15/12/2026', 'A', 'X', 'Y']])
  const grid = [...out.match(/<w:tblGrid>.*?<\/w:tblGrid>/)[0].matchAll(/w:w="(\d+)"/g)].map((m) => +m[1])
  assert.equal(grid[0], 1250)
  assert.equal(grid.reduce((a, b) => a + b), 8804)
  assert.ok(out.includes('<w:tcW w:w="1250"'))
})

test('Record of Changes: cells are left-aligned whether the template names the style Bang or Bang0', () => {
  for (const style of ['Bang', 'Bang0']) {
    const row = `<w:tr><w:tc><w:p><w:pPr><w:pStyle w:val="${style}"/></w:pPr></w:p></w:tc></w:tr>`
    const prefix = `<w:p><w:r><w:t>Record of Changes</w:t></w:r></w:p><w:tbl>${row}${row}</w:tbl>`
    const out = fillChanges(prefix, [['15/12/2026']])
    assert.ok(out.includes(`<w:pStyle w:val="${style}"/><w:jc w:val="left"/></w:pPr>`), style)
  }
})

test('page numbers: an empty footer gets the page number of the Report 3 template, right-aligned "n | Page"', () => {
  const footer = pageNumberFooter('<w:ftr><w:p><w:pPr><w:pStyle w:val="Footer"/></w:pPr></w:p></w:ftr>')
  assert.match(footer, /<w:jc w:val="right"\/><\/w:pPr>.* PAGE   \\\* MERGEFORMAT .*<w:t xml:space="preserve"> \| <\/w:t>.*<w:t>Page<\/w:t>/)
  assert.ok(footer.endsWith('</w:sdt><w:p><w:pPr><w:pStyle w:val="Footer"/></w:pPr></w:p></w:ftr>'))
  assert.throws(() => pageNumberFooter('<w:ftr><w:p><w:r><w:t>x</w:t></w:r></w:p></w:ftr>'))
})
