import test from 'node:test'
import assert from 'node:assert/strict'
import { drawioUrl, svgToDrawio } from '../lib/drawio.mjs'
import { toPandoc } from '../lib/markdown.mjs'

test('svgToDrawio: ô, chữ, đường nối thành đối tượng sửa được, nền trong suốt không tô', () => {
  const out = svgToDrawio('<svg viewBox="0 0 100 50"><g><title>bỏ</title><rect x="10" y="10" width="20" height="10" fill="#0000" style="stroke:#333;stroke-width:1;"/>' +
    '<text x="1" y="9" font-size="10" textLength="20" font-weight="700">A &lt;B&gt; &#171;</text>' +
    '<line x1="0" y1="0" x2="10" y2="0" style="stroke:#333;"/><line x1="10" y1="0" x2="10" y2="9" style="stroke:#333;"/>' +
    '<path d="M0,0 C1,1 2,2 30,30" fill="none" style="stroke:#333;"/></g></svg>', 'thu')
  assert.match(out, /fillColor=none;strokeColor=#333;[^"]*" vertex="1" parent="1"><mxGeometry x="6" y="6" width="12" height="6"/)
  assert.match(out, /value="A &lt;B&gt; «"/)
  assert.equal(out.match(/edge="1"/g).length, 1, 'hai đoạn nối tiếp gộp thành một đường')
  assert.equal(out.match(/shape=stencil/g).length, 1)
  assert.doesNotMatch(out, /bỏ/)
  assert.match(svgToDrawio('<svg viewBox="0 0 9 9"><rect x="0" y="0" width="9" height="9" fill="#000" fill-opacity="0"/></svg>', 'v'), /fillColor=none;strokeColor=none/)
})

test('chỉ sơ đồ mới có liên kết draw.io, ảnh chụp màn hình thì không', () => {
  assert.match(drawioUrl('../diagrams/r1-context.png'), /^https:\/\/app\.diagrams\.net\/#Uhttps%3A%2F%2Fraw\.githubusercontent\.com%2F.*r1-context\.drawio$/)
  assert.equal(drawioUrl('../thiet-ke/chup/lat-27/a.png'), null)
  const md = toPandoc('![X | y.](../diagrams/r1-context.png)\n\n![Z.](../thiet-ke/chup/a.png)\n', { fig: 0, tab: 0 })
  assert.equal(md.match(/HYPERLINK/g).length, 1)
  assert.match(md, /!\[Figure 2\. Z\.\]\(\.\.\/thiet-ke\/chup\/a\.png\)/)
})
