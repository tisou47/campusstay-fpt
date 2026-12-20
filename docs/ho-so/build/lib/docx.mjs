// Ghép phần đầu của mẫu v2 (bìa, mục lục, Record of Changes) với thân bài pandoc sinh, nén lại cố định.
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate'

// Thời điểm cố định cho mọi file sinh ra (pandoc đọc SOURCE_DATE_EPOCH; zip dùng mtime này).
export const FIXED_DATE = new Date(Date.UTC(2026, 11, 15))
const MARKER = /(\[\[(?:TEAM:|PENDING)[^\]]*\]\])/

const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
const run = (text) => text.split(MARKER).filter(Boolean).map((part) =>
  MARKER.test(part)
    ? `<w:r><w:rPr><w:rStyle w:val="Marker"/></w:rPr><w:t xml:space="preserve">${esc(part)}</w:t></w:r>`
    : `<w:r><w:t xml:space="preserve">${esc(part)}</w:t></w:r>`).join('')

/** Phần thân mẫu từ đầu tới hết đoạn Heading1 thứ `cut` (cut = 0: tới trước Heading1 đầu tiên). */
export function templatePrefix(docXml, cut) {
  const start = docXml.indexOf('>', docXml.indexOf('<w:body')) + 1
  let seen = 0
  for (const m of docXml.slice(start).matchAll(/<w:p[ >][\s\S]*?<\/w:p>/g)) {
    if (!/<w:pStyle w:val="Heading1"\/>/.test(m[0])) continue
    if (seen === cut) return docXml.slice(start, start + m.index)
    if (++seen === cut) return docXml.slice(start, start + m.index + m[0].length)
  }
  throw new Error(`Mẫu không có đủ ${cut} đoạn Heading1`)
}

/** Điền bảng Record of Changes: giữ dòng tiêu đề, mỗi thay đổi một dòng nhân từ dòng trống đầu tiên. */
export function fillChanges(prefix, changes) {
  const i = prefix.indexOf('Record of Changes')
  if (i < 0) return prefix
  const t0 = prefix.indexOf('<w:tbl>', i)
  const t1 = prefix.indexOf('</w:tbl>', t0)
  const tbl = prefix.slice(t0, t1)
  const rows = tbl.match(/<w:tr[ >][\s\S]*?<\/w:tr>/g)
  const blank = rows[1]
  const filled = (changes.length ? changes : [[]]).map((cells) => {
    let k = 0
    return blank.replace(/(<w:p[ >][\s\S]*?)(<\/w:p>)/g, (_, p, end) => p + run(cells[k++] ?? '') + end)
      .replace(/<w:pStyle w:val="(Bang0?)"\/><\/w:pPr>/g, '<w:pStyle w:val="$1"/><w:jc w:val="left"/></w:pPr>')
  })
  const head = tbl.slice(0, tbl.indexOf(rows[1]))
  // cột ngày rộng hơn để 15/12/2026 không bị ngắt dòng (tổng giữ 8804)
  const widen = (x) => x.replace(/w:w="990"/g, 'w:w="1250"').replace(/w:w="810"/g, 'w:w="650"').replace(/w:w="5770"/g, 'w:w="5670"')
  return prefix.slice(0, t0) + widen(head + filled.join('')) + prefix.slice(t1)
}

/** Bìa R7: bảng nhóm, thành viên (`Tên|MSSV; …`), GVHD, mã đề tài. Thiếu khóa thì dừng, không in chỗ điền của mẫu. */
function fillR7Cover(prefix, meta) {
  for (const k of ['project', 'group', 'members', 'supervisor', 'code', 'campus', 'date']) {
    if (!meta[k]) throw new Error(`Bìa Report 7 thiếu khóa "${k}:" ở đầu r7-final-report.md`)
  }
  const members = meta.members.split(';').map((m) => m.split('|').map((x) => x.trim()).join(' – '))
  let i = 0
  const setCell = (xml, label, text) => xml.replace(/<w:tr[ >][\s\S]*?<\/w:tr>/g, (row) => !row.includes(`<w:t>${label}</w:t>`) ? row
    : row.replace(/(<w:p [^>]*>(?:(?!<w:p )[\s\S])*?<\/w:pPr>)(?:(?!<w:p )[\s\S])*?(<\/w:p><\/w:tc><\/w:tr>)$/, (_, head, end) => head +
      `<w:r><w:rPr><w:bCs/><w:sz w:val="28"/></w:rPr><w:t>${esc(text)}</w:t></w:r>${end}`))
  const out = prefix
    .replace('[Project name]', () => esc(meta.project))
    .replace('&lt;Group Name&gt;', () => esc(meta.group))
    .replace(/<w:p (?:(?!<w:p )[\s\S])*?&lt;Member name&gt;[\s\S]*?<\/w:p>/g, (p) => i >= members.length ? ''
      : p.replace(/(<\/w:pPr>)[\s\S]*(<\/w:p>)$/, (_, a, b) => `${a}<w:r><w:rPr><w:bCs/><w:szCs w:val="28"/></w:rPr><w:t>${esc(members[i++])}</w:t></w:r>${b}`))
    .replace(/<w:tr (?:(?!<w:tr )[\s\S])*?<w:t>Ext Supervisor<\/w:t>[\s\S]*?<\/w:tr>/, '')
    .replace('- Hanoi, &lt;month&gt;/&lt;year&gt; -', () => `- ${esc(meta.campus)}, ${esc(meta.date)} -`)
  return setCell(setCell(out, 'Supervisor', meta.supervisor), 'Capstone Project code', meta.code)
}

export function fillCover(prefix, meta) {
  if (prefix.includes('[Project name]')) return fillR7Cover(prefix, meta)
  return prefix
    .replace('&lt;Campus&gt;', esc(meta.campus ?? '&lt;Campus&gt;'))
    .replace('&lt;Month&gt; &lt;Year&gt;', esc(meta.date ?? '&lt;Month&gt; &lt;Year&gt;'))
}

/** Bảng của pandoc: viền như bảng của mẫu, dòng tiêu đề in đậm, nền hồng nhạt FFE8E1 như mẫu. */
function styleTables(xml) {
  return xml
    .replace(/<w:tblStyle w:val="Table" \/>/g, '<w:tblStyle w:val="TableGrid"/>')
    .replace(/<w:tblW w:type="auto" w:w="0" \/>/g, '<w:tblW w:type="pct" w:w="5000"/>')
    .replace(/<w:tr><w:trPr><w:tblHeader w:val="on" \/><\/w:trPr>[\s\S]*?<\/w:tr>/g, (row) => row
      .replace(/<w:tcPr \/>/g, '<w:tcPr><w:shd w:val="clear" w:color="auto" w:fill="FFE8E1"/></w:tcPr>')
      .replace(/<w:r><w:t/g, '<w:r><w:rPr><w:b/></w:rPr><w:t')
      .replace(/<w:r><w:rPr>(?!<w:b\/>)/g, '<w:r><w:rPr><w:b/>'))
    // Chữ trong bảng theo kiểu "Bang" của mẫu (Tahoma 9pt) thay vì Normal 11pt, canh trái vì canh đều trong cột hẹp giãn chữ (Leader chọn 19/12/2026).
    .replace(/<w:tbl>[\s\S]*?<\/w:tbl>/g, (t) => t.replace(/<w:pStyle w:val="Compact" \/>/g, '<w:pStyle w:val="Bang0"/><w:jc w:val="left"/>')
      // cột hẹp: cho Word ngắt dòng sau dấu gạch dưới thay vì gãy giữa từ (REFUND_PERCENT_NO_SHOW)
      .replace(/(<w:t(?: [^>]*)?>)([^<]*)(<\/w:t>)/g, (_, o, text, c) => o + text.replace(/([A-Za-z])_(?=[A-Za-z])/g, '$1_\u200B') + c))
}

// Chỉ mẫu R3 có kiểu Caption; mẫu nào thiếu kiểu nào thì thêm đúng định nghĩa của mẫu R3.
const R3_STYLES = {
  Caption: '<w:style w:type="paragraph" w:styleId="Caption"><w:name w:val="caption"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:spacing w:before="60" w:after="200" w:line="360" w:lineRule="auto"/><w:jc w:val="center"/></w:pPr><w:rPr><w:rFonts w:ascii="Arial" w:eastAsia="Times New Roman" w:hAnsi="Arial" w:cs="Times New Roman"/><w:b/><w:iCs/><w:color w:val="44546A" w:themeColor="text2"/><w:sz w:val="18"/><w:szCs w:val="18"/></w:rPr></w:style>',
  Bang0: '<w:style w:type="paragraph" w:customStyle="1" w:styleId="Bang0"><w:name w:val="Bang"/><w:basedOn w:val="Normal"/><w:pPr><w:spacing w:before="80" w:after="80" w:line="240" w:lineRule="auto"/></w:pPr><w:rPr><w:rFonts w:ascii="Tahoma" w:eastAsia="Times New Roman" w:hAnsi="Tahoma" w:cs="Tahoma"/><w:sz w:val="18"/><w:szCs w:val="18"/><w:lang w:val="en-US"/></w:rPr></w:style>',
}

const NOTE_STYLE = '<w:style w:type="paragraph" w:customStyle="1" w:styleId="CaptionNote"><w:name w:val="Caption Note"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:pPr><w:spacing w:before="0" w:after="200" w:line="300" w:lineRule="auto"/><w:jc w:val="center"/></w:pPr><w:rPr><w:i/><w:iCs/><w:color w:val="44546A" w:themeColor="text2"/><w:sz w:val="18"/><w:szCs w:val="18"/></w:rPr></w:style>'

const TOF_STYLE = '<w:style w:type="paragraph" w:styleId="TableofFigures"><w:name w:val="table of figures"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:uiPriority w:val="99"/><w:unhideWhenUsed/><w:pPr><w:spacing w:after="0"/><w:jc w:val="left"/></w:pPr></w:style>'

const field = (instr, result) => '<w:r><w:fldChar w:fldCharType="begin"/></w:r>' +
  `<w:r><w:instrText xml:space="preserve"> ${instr} </w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r>` +
  `<w:r><w:t>${result}</w:t></w:r><w:r><w:fldChar w:fldCharType="end"/></w:r>`

/** Chú thích hình, bảng: kiểu Caption, số là trường SEQ để Word lập được mục lục; hình canh giữa và dính với chú thích bên dưới. */
export function captions(xml) {
  return xml
    .replace(/<w:pPr><w:pStyle w:val="(Image|Table)Caption" \/><\/w:pPr><w:r><w:t xml:space="preserve">(Figure|Table) (\d+)/g,
      (_, kind, label, n) => `<w:pPr><w:pStyle w:val="Caption"/>${kind === 'Table' ? '<w:keepNext/>' : ''}</w:pPr>` +
        `<w:r><w:t xml:space="preserve">${label} </w:t></w:r>${field(`SEQ ${label} \\* ARABIC`, n)}<w:r><w:t xml:space="preserve">`)
    // Chú thích hình dạng "Tên ngắn | câu kết luận": mục lục hình chỉ lấy tên ngắn (đoạn Caption), câu kết luận nằm ở đoạn CaptionNote ngay dưới.
    .replace(/<w:pPr><w:pStyle w:val="Caption"\/><\/w:pPr>((?:(?!<\/w:p>)[\s\S])*?)<w:t xml:space="preserve">\. ([^<|]*?) \| ([^<]*)<\/w:t><\/w:r><\/w:p>/g,
      (_, head, title, note) => `<w:pPr><w:pStyle w:val="Caption"/><w:keepNext/><w:spacing w:after="40"/></w:pPr>${head}<w:t xml:space="preserve">. ${title}</w:t></w:r></w:p>` +
        `<w:p><w:pPr><w:pStyle w:val="CaptionNote"/></w:pPr><w:r><w:t xml:space="preserve">${note}</w:t></w:r></w:p>`)
    .replace(/<w:pStyle w:val="CaptionedFigure" \/>/g, '<w:keepNext/><w:jc w:val="center"/>')
}

/** Mục lục hình và mục lục bảng, đặt ngay sau mục lục của mẫu; loại nào không có thì bỏ. */
export function captionLists(prefix, body) {
  const lists = [['Figure', 'List of Figures'], ['Table', 'List of Tables']]
    .filter(([label]) => body.includes(` SEQ ${label} `))
    .map(([label, title]) => `<w:p><w:pPr><w:pStyle w:val="TOCHeading"/><w:pageBreakBefore/></w:pPr><w:r><w:rPr><w:b/></w:rPr><w:t>${title}</w:t></w:r></w:p>` +
      `<w:p>${field(`TOC \\h \\z \\c "${label}"`, 'Right-click here and choose Update Field to build this list.')}</w:p>`).join('')
  if (!prefix.includes('</w:sdt>')) throw new Error('Mẫu không có mục lục để đặt mục lục hình và bảng')
  return prefix.replace('</w:sdt>', () => '</w:sdt>' + lists)
}

/** Canh đều hai bên: đặt ở Normal nên thân bài, chữ trong bảng đều theo; chỗ mẫu canh giữa vẫn giữ. */
export function bodyStyles(styles) {
  let out = styles.replace(/(<w:style [^>]*w:styleId="Normal"[^>]*>(?:(?!<w:pPr>)[\s\S])*?)(<\/w:style>)/, '$1<w:pPr><w:jc w:val="both"/></w:pPr>$2')
  if (out === styles) throw new Error('Mẫu không có kiểu Normal như mong đợi')
  // Dòng mục lục canh đều thì giãn chữ: mục lục và mục lục hình, bảng canh trái.
  out = out.replace(/<w:style [^>]*w:styleId="TOC[1-9]"[^>]*>[\s\S]*?<\/w:style>/g, (s) => s.includes('</w:pPr>')
    ? s.replace('</w:pPr>', '<w:jc w:val="left"/></w:pPr>')
    : s.replace(/(<w:rPr>|<\/w:style>)/, '<w:pPr><w:jc w:val="left"/></w:pPr>$1'))
  // Khối mã (pseudocode, cây thư mục): canh trái, chữ đơn cách, không giãn chữ như thân bài.
  out = out.replace(/(<w:style [^>]*w:styleId="SourceCode"[^>]*>[\s\S]*?<w:pPr>)/, '$1<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/><w:jc w:val="left"/>')
  const missing = Object.entries({ ...R3_STYLES, TableofFigures: TOF_STYLE, CaptionNote: NOTE_STYLE }).filter(([id]) => !styles.includes(`w:styleId="${id}"`)).map(([, xml]) => xml).join('')
  return out.replace('</w:styles>', () => missing + CODE_CHAR + MARKER_STYLE + '</w:styles>')
}

const CODE_CHAR = '<w:style w:type="character" w:customStyle="1" w:styleId="VerbatimChar"><w:name w:val="Verbatim Char"/><w:rPr><w:rFonts w:ascii="Consolas" w:hAnsi="Consolas" w:cs="Consolas"/><w:sz w:val="17"/><w:szCs w:val="17"/></w:rPr></w:style>'
const MARKER_STYLE = '<w:style w:type="character" w:customStyle="1" w:styleId="Marker"><w:name w:val="Marker"/><w:rPr><w:shd w:val="clear" w:color="auto" w:fill="FFFF00"/></w:rPr></w:style>'


// Vùng in của mẫu A4 lề 1 inch là 16 × 24,7 cm; chừa chỗ cho chú thích nên ảnh cao tối đa 22 cm (EMU: 1 cm = 360000).
const MAX_W = 5760000, MAX_H = 7920000

/** Thu nhỏ ảnh của thân bài cho vừa trang; pandoc chỉ thu theo chiều ngang. */
export function fitImages(xml) {
  return xml.replace(/<w:drawing>[\s\S]*?<\/w:drawing>/g, (dr) => {
    const [, cx, cy] = dr.match(/<wp:extent cx="(\d+)" cy="(\d+)"\s*\/>/) ?? []
    if (!cx) return dr
    const k = Math.min(1, MAX_W / cx, MAX_H / cy)
    if (k === 1) return dr
    const w = Math.round(cx * k), h = Math.round(cy * k)
    return dr.replace(/(<wp:extent|<a:ext) cx="\d+" cy="\d+"/g, `$1 cx="${w}" cy="${h}"`)
  })
}

// Số trang theo kiểu của mẫu R3 (footer1.xml): canh phải, vạch xám phía trên, dạng "6 | Page".
const R3_PAGE_NUMBER = '<w:sdt><w:sdtPr><w:docPartObj><w:docPartGallery w:val="Page Numbers (Bottom of Page)"/><w:docPartUnique/></w:docPartObj></w:sdtPr>' +
  '<w:sdtEndPr><w:rPr><w:color w:val="7F7F7F" w:themeColor="background1" w:themeShade="7F"/><w:spacing w:val="60"/></w:rPr></w:sdtEndPr><w:sdtContent>' +
  '<w:p><w:pPr><w:pStyle w:val="Footer"/><w:pBdr><w:top w:val="single" w:sz="4" w:space="1" w:color="D9D9D9" w:themeColor="background1" w:themeShade="D9"/></w:pBdr><w:jc w:val="right"/></w:pPr>' +
  field('PAGE   \\* MERGEFORMAT', '1') + '<w:r><w:t xml:space="preserve"> | </w:t></w:r><w:r><w:rPr><w:color w:val="7F7F7F" w:themeColor="background1" w:themeShade="7F"/><w:spacing w:val="60"/></w:rPr><w:t>Page</w:t></w:r></w:p></w:sdtContent></w:sdt>'

/** Footer trống của mẫu (R1, R2, R4–R7): thêm số trang như mẫu R3, giữ đoạn Footer trống ở cuối như R3. */
export function pageNumberFooter(footer) {
  const out = footer.replace(/<w:p><w:pPr><w:pStyle w:val="Footer"\/><\/w:pPr><\/w:p>/, (p) => R3_PAGE_NUMBER + p)
  if (out === footer) throw new Error('Footer của mẫu không còn là một đoạn Footer trống')
  return out
}

export function renderDocx({ pandoc, templatePath, cutAfterHeading1, meta, changes, markdown, outPath, resourcePath }) {
  const tmp = mkdtempSync(join(tmpdir(), 'hoso-pandoc-'))
  try {
    writeFileSync(join(tmp, 'in.md'), markdown)
    // Ảnh thiếu chỉ là cảnh báo của pandoc (Word mất hình mà build vẫn qua), nên coi mọi cảnh báo là lỗi.
    try {
      execFileSync(pandoc, [join(tmp, 'in.md'), '-f', 'markdown', '-t', 'docx', '--reference-doc', resolve(templatePath),
        '--resource-path', resourcePath, '--fail-if-warnings', '-o', join(tmp, 'out.docx')],
      { cwd: resourcePath, env: { ...process.env, SOURCE_DATE_EPOCH: String(FIXED_DATE.getTime() / 1000) }, stdio: ['ignore', 'ignore', 'pipe'] })
    } catch (e) {
      throw new Error(`pandoc lỗi khi sinh ${outPath}:\n${String(e.stderr ?? e.message).trim()}`)
    }
    const files = unzipSync(new Uint8Array(readFileSync(join(tmp, 'out.docx'))))
    const tpl = unzipSync(new Uint8Array(readFileSync(templatePath)))
    const tplDoc = strFromU8(tpl['word/document.xml'])
    const prefix = fillChanges(fillCover(templatePrefix(tplDoc, cutAfterHeading1), meta), changes)

    // Phần đầu dùng quan hệ (ảnh logo, header) của mẫu: pandoc giữ quan hệ của reference doc, kiểm cho chắc.
    const rels = strFromU8(files['word/_rels/document.xml.rels'])
    const tplRels = strFromU8(tpl['word/_rels/document.xml.rels'])
    const target = (xml, id) => (xml.match(new RegExp(`<Relationship [^>]*Id="${id}"[^>]*>`)) || [''])[0].match(/Target="([^"]+)"/)?.[1]
    for (const [, id] of prefix.matchAll(/r:(?:embed|id|link)="([^"]+)"/g)) {
      if (target(rels, id) !== target(tplRels, id)) throw new Error(`${templatePath}: quan hệ ${id} của phần bìa không có trong file pandoc sinh`)
    }

    let doc = strFromU8(files['word/document.xml'])
    // Phần đầu của mẫu dùng w14:, mc:… nên gốc tài liệu lấy của mẫu, cộng các namespace pandoc khai mà mẫu không có.
    const tplRoot = tplDoc.match(/<w:document[^>]*>/)[0]
    const extra = [...doc.match(/<w:document[^>]*>/)[0].matchAll(/\sxmlns:(\w+)="[^"]*"/g)]
      .filter((m) => !tplRoot.includes(`xmlns:${m[1]}=`)).map((m) => m[0]).join('')
    doc = doc.replace(/<w:document[^>]*>/, tplRoot.replace(/>$/, extra + '>'))
    const bodyAt = doc.indexOf('>', doc.indexOf('<w:body')) + 1
    // Thân bài của mẫu dùng Normal; Body Text của mẫu là Times New Roman nên bỏ kiểu pandoc gán cho các đoạn sau đoạn đầu.
    const body = captions(fitImages(styleTables(doc.slice(bodyAt)))).replace(/<w:pStyle w:val="BodyText" \/>/g, '')
    doc = doc.slice(0, bodyAt) + captionLists(prefix, body) + body
    files['word/document.xml'] = strToU8(doc)

    let styles = strFromU8(files['word/styles.xml'])
    styles = styles.replace(/<w:style w:type="character" w:customStyle="1" w:styleId="Marker">[\s\S]*?<\/w:style>/, '')
    files['word/styles.xml'] = strToU8(bodyStyles(styles))

    // Mẫu để trống footer thì thêm số trang theo kiểu R3.
    const sect = doc.lastIndexOf('<w:sectPr')
    const footerId = doc.slice(sect).match(/<w:footerReference w:type="default" r:id="([^"]+)"/)?.[1]
    const footerPath = footerId && 'word/' + target(rels, footerId)
    if (!files[footerPath]) throw new Error(`${templatePath}: không tìm thấy footer để đánh số trang`)
    const footer = strFromU8(files[footerPath])
    if (!footer.includes(' PAGE ')) { // mẫu R3 đã có số trang, giữ nguyên
      files[footerPath] = strToU8(pageNumberFooter(footer))
    }

    // Word hỏi cập nhật mục lục khi mở file.
    let settings = strFromU8(files['word/settings.xml'])
    if (!settings.includes('w:updateFields')) settings = settings.replace(/(<w:settings[^>]*>)/, '$1<w:updateFields w:val="true"/>')
    files['word/settings.xml'] = strToU8(settings)

    const names = Object.keys(files).sort((a, b) => (a === '[Content_Types].xml' ? -1 : b === '[Content_Types].xml' ? 1 : a < b ? -1 : 1))
    const zip = zipSync(Object.fromEntries(names.map((n) => [n, [files[n], { mtime: FIXED_DATE }]])), { level: 6 })
    writeFileSync(outPath, zip)
  } catch (e) {
    if (e.stderr) e.message += '\n' + e.stderr.toString()
    throw e
  } finally {
    rmSync(tmp, { recursive: true, force: true })
  }
}
