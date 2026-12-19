import { test } from 'node:test'
import assert from 'node:assert/strict'
import { cpSync, mkdtempSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { unzipSync, strFromU8 } from 'fflate'
import { build } from '../build.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const mau = join(here, '..', '..', 'mau')

function setup() {
  const dir = mkdtempSync(join(tmpdir(), 'hoso-'))
  cpSync(join(here, 'fixtures', 'mini'), dir, { recursive: true })
  return dir
}
const opts = (dir, out) => ({ hoSo: dir, mau, out, diagrams: null, quiet: true })
const docXml = (file) => strFromU8(unzipSync(new Uint8Array(readFileSync(file)))['word/document.xml'])

test('two builds are byte-identical', async () => {
  const dir = setup()
  const a = join(dir, 'a'), b = join(dir, 'b')
  await build(opts(dir, a))
  await build(opts(dir, b))
  const files = readdirSync(a).filter((f) => f.endsWith('.docx'))
  assert.equal(files.length, 2)
  for (const f of files) assert.ok(readFileSync(join(a, f)).equals(readFileSync(join(b, f))), f)
})

test('team marker missing from list fails', async () => {
  const dir = setup()
  const md = join(dir, 'r3-software-requirement-specification.md')
  writeFileSync(md, readFileSync(md, 'utf8').replace('Flow text.', 'Flow [[TEAM: T99 who]].'))
  await assert.rejects(build(opts(dir, join(dir, 'x'))), (e) => e.message.includes('r3-software-requirement-specification.md:') && e.message.includes('T99'))
})

test('cover and record of changes kept', async () => {
  const dir = setup()
  const out = join(dir, 'o')
  const res = await build(opts(dir, out))
  assert.equal(res.counts.team, 2)
  assert.deepEqual(res.counts.perReport.R3, { team: 1, pending: ['20d'] })
  assert.equal(res.counts.pending, 4)
  const xml = docXml(join(out, 'SEP490_Report3_Software_Requirement_Specification.docx'))
  assert.ok(xml.includes('Record of Changes'))
  assert.ok(xml.includes('15/12/2026'))
  assert.ok(xml.includes('Ho Chi Minh City, December 2026'))
  assert.ok(!xml.includes('&lt;Campus&gt;'))
  assert.match(xml, /w:rStyle w:val="Marker"/)
  assert.match(xml, /<w:pStyle w:val="Heading2" \/>[\s\S]{0,200}1\. Introduction/)
  assert.ok(!xml.includes('&lt;&lt;Sample'))
  assert.ok(!xml.includes('This template follows ISO/IEC 29110'))
  assert.ok(xml.includes('Table 1. Business terms.'))
})

test('every namespace prefix used in document.xml is declared on the root', async () => {
  const dir = setup()
  const out = join(dir, 'o')
  await build(opts(dir, out))
  const xml = docXml(join(out, 'SEP490_Report3_Software_Requirement_Specification.docx'))
  const declared = new Set([...xml.matchAll(/xmlns:(\w+)=/g)].map((m) => m[1]))
  const used = new Set([...xml.matchAll(/<\/?(\w+):\w+|\s(\w+):\w+=/g)].map((m) => m[1] || m[2]).filter((p) => p !== 'xmlns' && p !== 'xml'))
  for (const p of used) assert.ok(declared.has(p), `prefix ${p} not declared`)
})

test('markers are shaded yellow and tables span the page width', async () => {
  const dir = setup()
  const out = join(dir, 'o')
  await build(opts(dir, out))
  const files = unzipSync(new Uint8Array(readFileSync(join(out, 'SEP490_Report3_Software_Requirement_Specification.docx'))))
  const styles = strFromU8(files['word/styles.xml'])
  assert.match(styles, /w:styleId="Marker">[\s\S]*?<w:shd [^>]*w:fill="FFFF00"/)
  const xml = strFromU8(files['word/document.xml'])
  assert.ok(!xml.includes('<w:tblW w:type="auto" w:w="0" />'))
  assert.match(xml, /<w:tblW w:type="pct" w:w="5000" ?\/>/)
})

test('missing image fails the build', async () => {
  const dir = setup()
  const md = join(dir, 'r3-software-requirement-specification.md')
  writeFileSync(md, readFileSync(md, 'utf8').replace('![Second figure.](fig.png)', '![Second figure.](nope.png)'))
  await assert.rejects(build(opts(dir, join(dir, 'x'))), (e) => e.message.includes('nope.png'))
})

test('image paths resolve from the report folder whatever the working directory', async () => {
  const dir = setup()
  cpSync(join(dir, 'fig.png'), join(dir, 'pics', 'fig.png'), { recursive: true })
  const md = join(dir, 'r3-software-requirement-specification.md')
  writeFileSync(md, readFileSync(md, 'utf8').replace('![Second figure.](fig.png)', '![Second figure.](pics/../pics/fig.png)'))
  const cwd = process.cwd()
  process.chdir(tmpdir())
  try { await build(opts(dir, join(dir, 'x'))) } finally { process.chdir(cwd) }
  const media = Object.keys(unzipSync(new Uint8Array(readFileSync(join(dir, 'x', 'SEP490_Report3_Software_Requirement_Specification.docx'))))).filter((f) => f.startsWith('word/media/rId'))
  assert.equal(media.length, 2)
})

test('body paragraphs keep the template body font (no Times New Roman Body Text)', async () => {
  const dir = setup()
  const md = join(dir, 'r3-software-requirement-specification.md')
  writeFileSync(md, readFileSync(md, 'utf8').replace('Flow text.', 'Flow text.\n\nSecond paragraph.'))
  const out = join(dir, 'o')
  await build(opts(dir, out))
  const xml = docXml(join(out, 'SEP490_Report3_Software_Requirement_Specification.docx'))
  assert.ok(!xml.includes('<w:pStyle w:val="BodyText"'), 'BodyText style still used')
})

test('table cells use the template table text style', async () => {
  const dir = setup()
  const out = join(dir, 'o')
  await build(opts(dir, out))
  const xml = docXml(join(out, 'SEP490_Report3_Software_Requirement_Specification.docx'))
  const tables = xml.match(/<w:tbl>[\s\S]*?<\/w:tbl>/g).slice(-1)[0]
  assert.ok(tables.includes('<w:pStyle w:val="Bang0"'), 'no Bang0 in table')
  assert.ok(!tables.includes('<w:pStyle w:val="Compact"'))
})

test('table header row uses the template header colour', async () => {
  const dir = setup()
  const out = join(dir, 'o')
  await build(opts(dir, out))
  const xml = docXml(join(out, 'SEP490_Report3_Software_Requirement_Specification.docx'))
  const body = xml.match(/<w:tbl>[\s\S]*?<\/w:tbl>/g).slice(-1)[0]
  assert.match(body, /w:fill="FFE8E1"/)
  assert.ok(!body.includes('w:fill="F2F2F2"'))
})

test('text is justified, captions are numbered fields and both lists follow the table of contents', async () => {
  const dir = setup()
  const out = join(dir, 'o')
  await build(opts(dir, out))
  for (const f of ['SEP490_Report3_Software_Requirement_Specification.docx', 'SEP490_Report7_Final_Project_Report.docx']) {
    const files = unzipSync(new Uint8Array(readFileSync(join(out, f))))
    const styles = strFromU8(files['word/styles.xml'])
    assert.match(styles.match(/<w:style [^>]*w:styleId="Normal"[\s\S]*?<\/w:style>/)[0], /<w:jc w:val="both"\/>/)
    for (const id of ['TOC1', 'TableofFigures']) assert.match(styles.match(new RegExp('<w:style [^>]*w:styleId="' + id + '"[\\s\\S]*?</w:style>'))[0], /<w:jc w:val="left"\/>/, id)
    for (const id of ['Caption', 'Bang0']) assert.equal(styles.split(`w:styleId="${id}"`).length, 2, `${f}: ${id}`)
    const xml = strFromU8(files['word/document.xml'])
    assert.ok(!/(Image|Table)Caption"/.test(xml), f)
    assert.ok(!/<w:pStyle w:val="Bang0"\/>(?!<w:jc w:val="left"\/>)/.test(xml.slice(xml.indexOf("Record of Changes"))), `${f}: chữ trong bảng thân bài canh trái`)
    const order = ['</w:sdt>', 'TOC \\h \\z \\c "Figure"', 'TOC \\h \\z \\c "Table"', 'SEQ Table', 'SEQ Figure'].map((s) => xml.indexOf(s))
    assert.ok(order.every((x, i) => x > (order[i - 1] ?? -1)), `${f}: ${order}`)
    // Chú thích bảng nằm trên bảng, chú thích hình nằm dưới hình.
    assert.match(xml.slice(xml.indexOf('SEQ Table')), /^(?:(?!<w:p>)[\s\S])*<\/w:p>\s*<w:tbl>/)
    assert.ok(xml.indexOf('</w:drawing>', order[3]) < order[4])
  }
})
