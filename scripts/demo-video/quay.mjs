// Chỉ chạy đúng với mã 54cd9bd và dữ liệu mẫu cũ (sv001 là AI180001). Kịch bản hiện tại: chay-thu-4-sinh-vien.mjs.
// Quay video demo dự phòng theo docs/demo/kich-ban-demo.md (12 bước), có chú thích chữ, không tiếng.
// Cách chạy và chuẩn bị: scripts/demo-video/README.md.
import { execFileSync } from 'node:child_process'
import { mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import ffmpeg from 'ffmpeg-static'
import { chromium } from 'playwright'

const HERE = dirname(fileURLToPath(import.meta.url))
const REPO = resolve(HERE, '../..')
const QL = process.env.WEB ?? 'http://localhost:5173' // tab quản lý
const SV = process.env.WEB_SV ?? 'http://[::1]:5173' // tab sinh viên: địa chỉ khác để giữ hai phiên đăng nhập
const MAILPIT = process.env.MAILPIT ?? 'http://localhost:8025'
const PG = process.env.PG_CONTAINER ?? 'campusstayfpt-postgres-1'
const DB = process.env.PG_DB ?? 'campusstay_fpt'
const BAO_VE = process.env.KICH_BAN === 'bao-ve' // docs/demo/kich-ban-bao-ve.md: có các module mới, bước đánh số lại từ 1
const EMAIL = 'manager.tanuyen@fpt.edu.vn'
const PASSWORD = process.env.MANAGER_PASSWORD ?? 'Admin@123' // mật khẩu demo mà scripts/demo-reset.ps1 in ra
const SPEED = Number(process.env.SPEED ?? 1.4) // hệ số nhịp dừng: 1.4 cho video ~16 phút, 0.15 để chạy thử nhanh
const OUT = resolve(process.env.OUT ?? join(REPO, 'docs/demo/video'))
const SIZE = { width: 1366, height: 768 }

let page
let caption = ''
const marks = [] // { buoc, tieuDe, giay }
const t0 = Date.now()

const beat = (s) => page.waitForTimeout(s * 1000 * SPEED)

// ---------- chú thích, con trỏ ----------

// Mọi lớp phủ nằm trong một shadow root đóng: Playwright không tìm chữ trong đó, nên chú thích không làm sai các bước tìm chữ trên trang.
const OVERLAY = () => {
  let root
  const CSS = {
    cap: 'position:fixed;left:50%;bottom:18px;transform:translateX(-50%);max-width:1180px;z-index:3;background:rgba(20,20,20,.86);' +
      'color:#fff;font:500 19px/1.45 "Be Vietnam Pro",Segoe UI,sans-serif;padding:10px 20px;border-radius:10px;' +
      'border-left:6px solid #F26F21;box-shadow:0 4px 18px rgba(0,0,0,.35)',
    card: 'position:fixed;inset:0;z-index:1;display:grid;place-items:center;background:rgba(255,255,255,.93);font-family:"Be Vietnam Pro",Segoe UI,sans-serif',
    mail: 'position:fixed;top:90px;right:28px;width:360px;z-index:2;background:#fff;border:1px solid #ddd;border-radius:10px;' +
      'box-shadow:0 8px 28px rgba(0,0,0,.18);font:14px/1.5 Segoe UI,sans-serif;color:#222;overflow:hidden',
  }
  /** Hiện (html) hoặc gỡ (rỗng) một lớp phủ. */
  window.__csShow = (id, html) => {
    let el = root.getElementById(id)
    if (!html) return el?.remove()
    if (!el) {
      el = document.createElement('div')
      el.id = id
      el.style.cssText = CSS[id]
      root.appendChild(el)
    }
    el.innerHTML = html
  }
  const start = () => {
    const host = document.createElement('cs-overlay')
    host.style.cssText = 'position:fixed;inset:0;z-index:2147483647;pointer-events:none'
    document.documentElement.appendChild(host)
    root = host.attachShadow({ mode: 'closed' })
    const c = document.createElement('div')
    c.style.cssText = 'position:fixed;width:22px;height:22px;margin:-11px 0 0 -11px;border-radius:50%;z-index:4;' +
      'background:rgba(242,111,33,.35);border:2px solid #F26F21;transition:transform .12s;left:-50px;top:-50px'
    root.appendChild(c)
    addEventListener('mousemove', (e) => { c.style.left = e.clientX + 'px'; c.style.top = e.clientY + 'px' }, true)
    addEventListener('mousedown', () => { c.style.transform = 'scale(.6)' }, true)
    addEventListener('mouseup', () => { c.style.transform = 'scale(1)' }, true)
    window.__csCaption().then((t) => window.__csShow('cap', t))
  }
  if (document.readyState === 'loading') addEventListener('DOMContentLoaded', start)
  else start()
}

const show = (id, html) => page.evaluate(([id, html]) => window.__csShow?.(id, html), [id, html]).catch(() => {})

async function cap(text) {
  caption = text
  await show('cap', text)
}

const GOP = new Set(['1b', '2c', 10, 11]) // kịch bản bảo vệ: chạy tiếp trong cảnh trước, không thành cảnh riêng

/** Thẻ tiêu đề giữa màn hình khi sang bước mới, rồi chú thích dưới. */
async function buoc(so, tieuDe, moTa) {
  if (BAO_VE && GOP.has(so)) return cap(moTa)
  if (BAO_VE) so = marks.length + 1
  marks.push({ buoc: so, tieuDe, giay: (Date.now() - t0) / 1000 })
  console.log(`[${((Date.now() - t0) / 60000).toFixed(1)} phút] Bước ${so}: ${tieuDe}`)
  await cap('')
  await show('card', `<div style="text-align:center"><div style="color:#F26F21;font:700 30px/1.2 inherit;letter-spacing:.5px">BƯỚC ${so}</div>` +
    `<div style="color:#222;font:600 40px/1.3 inherit;margin-top:10px;max-width:1100px">${tieuDe}</div></div>`)
  await beat(3)
  await show('card', '')
  await cap(moTa)
  await beat(1.5)
}

// ---------- thao tác ----------

async function click(loc, after = 1.3) {
  await loc.scrollIntoViewIfNeeded()
  await loc.hover()
  await beat(0.6)
  await loc.click()
  await beat(after)
}

// .last(): nút X của hộp thoại cũng tên "Đóng", nút ở chân hộp thoại nằm sau nó.
// "loading": antd có lúc để sót biểu tượng này (vô hình) trong nút vừa chạy xong, và nó nằm trong tên của nút.
const btn = (name, scope = page) =>
  scope.getByRole('button', { name: new RegExp(`^(loading )?${name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}$`) }).last()
const dialog = (name) => page.getByRole('dialog').filter({ hasText: name, visible: true }).last()
const topDialog = () => page.getByRole('dialog').filter({ visible: true }).last()

async function go(url) {
  await page.goto(url)
  await page.waitForLoadState('networkidle')
  await cap(caption)
  await beat(1)
}

async function menu(name) {
  await click(page.getByRole('menuitem', { name, exact: true }), 1.8)
}

async function type(loc, text) {
  await loc.scrollIntoViewIfNeeded()
  await loc.click()
  await loc.fill('')
  await loc.pressSequentially(text, { delay: 60 * SPEED })
  await beat(0.6)
}

async function selectOption(combo, option) {
  await click(combo, 0.8)
  await click(page.locator('.ant-select-dropdown:visible .ant-select-item-option').filter({ hasText: option }).first(), 1.5)
}

/** Thanh giờ demo → Tùy chọn… → Số ngày → Tua, đọc báo cáo rồi OK. */
async function tua(ngay, docBaoCao = 6, mongDoi) {
  await click(btn('Tùy chọn…'), 0.8)
  const d = dialog('Tua thời gian')
  await type(d.getByLabel('Số ngày'), String(ngay))
  await click(btn('Tua', d), 0.5)
  const report = dialog('Kết quả chạy tác vụ')
  await report.waitFor({ timeout: 60_000 })
  if (mongDoi) await report.getByText(mongDoi).first().waitFor()
  console.log(`  báo cáo tua: ${(await report.innerText()).replaceAll('\n', ' | ')}`)
  await beat(docBaoCao)
  await click(btn('OK', report), 1.5)
}

/** Bấm rồi chờ thông báo ngắn (antd message tự tắt sau 3 giây): bắt đầu chờ trước khi bấm để không lỡ. */
async function clickToast(loc, text) {
  const seen = expectText(text)
  await click(loc, 0)
  await seen
  await beat(3)
}

async function expectText(text, timeout = 15_000) {
  await page.getByText(text).first().waitFor({ timeout })
}

/** Mã OTP mới nhất gửi tới email, đọc qua API của Mailpit. */
async function otp(email, sau) {
  for (let i = 0; i < 40; i++) {
    const r = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:"${email}"`)}&limit=1`)).json()
    const m = r.messages?.[0]
    if (m && new Date(m.Created) >= sau) {
      const msg = await (await fetch(`${MAILPIT}/api/v1/message/${m.ID}`)).json()
      const code = msg.Text.match(/\b(\d{6})\b/)?.[1]
      if (!code) throw new Error('Email không có mã 6 số')
      return { code, subject: m.Subject }
    }
    await new Promise((ok) => setTimeout(ok, 500))
  }
  throw new Error(`Không thấy email OTP cho ${email}`)
}

/** Đăng nhập sinh viên bằng OTP; email trong Mailpit hiện thành một khung nhỏ góc phải để người xem thấy mã lấy từ đâu. */
async function dangNhapSinhVien(mssv, email) {
  await go(`${SV}/login`)
  await click(page.getByRole('tab', { name: 'Sinh viên' }), 0.8)
  await type(page.getByLabel('MSSV'), mssv)
  const sau = new Date(Date.now() - 2000)
  await click(btn('Gửi mã'), 1.5)
  const { code, subject } = await otp(email, sau)
  await show('mail', `<div style="background:#2c3e50;color:#fff;padding:8px 14px;font-weight:600">Mailpit · hộp thư thử</div>` +
    `<div style="padding:12px 14px"><div style="color:#666">Tới: ${email}</div><div style="font-weight:600;margin:4px 0 10px">${subject}</div>` +
    `<div>Mã đăng nhập: <span style="font:700 26px/1 Consolas,monospace;letter-spacing:4px;color:#F26F21">${code}</span></div></div>`)
  await beat(3)
  await page.locator('.ant-otp input').first().click()
  await page.keyboard.type(code, { delay: 120 * SPEED })
  await beat(0.8)
  await show('mail', '')
  await click(btn('Đăng nhập'), 2)
}

function psql(file) {
  const out = execFileSync('docker', ['exec', '-i', PG, 'psql', '-U', 'campusstay', '-d', DB],
    { input: readFileSync(join(REPO, 'docs/demo', file)) }).toString()
  console.log(`  ${file}: ${out.trim().split('\n').join(' | ')}`)
  if (!out.includes('UPDATE 1')) throw new Error(`${file} không in UPDATE 1`)
}

// ---------- 12 bước ----------

async function buoc1() {
  await buoc(1, 'Tổng quan của quản lý KTX',
    'Quản lý đăng nhập. Giờ demo trên thanh xanh là <b>03/11/2026 08:00</b>: dữ liệu mẫu ghim mốc giờ để kịch bản đi được bất cứ hôm nào.')
  await go(`${QL}/login`)
  await click(page.getByRole('tab', { name: 'Nhân viên' }), 0.6)
  await type(page.getByLabel('Email'), EMAIL)
  await type(page.getByLabel('Mật khẩu'), PASSWORD)
  await click(btn('Đăng nhập'), 2.5)
  await expectText('Giờ demo: 03/11/2026')
  await cap('Kỳ <b>Fall2026</b>: lấp đầy <b>15,0%</b> (30 đang ở / 200 giường), 14 giường bảo trì. "Việc hôm nay" có số và nút <b>Mở</b>.')
  await selectOption(page.getByRole('combobox', { name: 'Kỳ' }), 'Fall2026')
  await expectText('15,0%')
  await beat(6)
  await cap('Kỳ <b>Spring2027</b>: thẻ <b>Tiền thu kỳ Spring2027 = 84.300.000 ₫</b>, ghi "Chỉ tính kỳ đang chọn"; biểu đồ là của cả KTX (mọi kỳ).')
  await selectOption(page.getByRole('combobox', { name: 'Kỳ' }), 'Spring2027')
  await expectText('84.300.000')
  await beat(6)
  await page.mouse.wheel(0, 500)
  await beat(3)
  await page.mouse.wheel(0, -500)
  if (BAO_VE) return
  await cap('Lướt nhóm menu <b>Phòng và kỳ</b>: Tòa nhà, Loại phòng, Kỳ học → Spring2027 → tab Giá.')
  await menu('Tòa nhà')
  await beat(2.5)
  await menu('Loại phòng')
  await beat(2.5)
  await menu('Kỳ học')
  await click(page.getByRole('link', { name: 'Spring2027' }).or(page.getByText('Spring2027', { exact: true })).first(), 1.5)
  await click(page.getByRole('tab', { name: 'Giá' }), 4)
}

async function buoc2() {
  await buoc(2, 'Sinh viên A gia hạn giường cũ',
    'Tab sinh viên (địa chỉ khác để giữ phiên quản lý). Sinh viên A <b>AI180001</b> đăng nhập bằng mã OTP gửi qua email (Mailpit).')
  if (!BAO_VE) await dangNhapSinhVien('AI180001', 'sv001@demo.campusstay.local') // kịch bản bảo vệ: đã đăng nhập ở cảnh báo hỏng
  await cap('Đợt gia hạn đóng <b>17:00 05/11</b>. A bấm <b>Gia hạn</b> giường đang ở.')
  await click(page.getByRole('menuitem', { name: 'Đăng ký phòng' }).or(page.getByRole('link', { name: 'Đăng ký phòng' })).first(), 3)
  await click(btn('Gia hạn'), 3)
  await cap('Có mã QR và nội dung chuyển khoản. Bản demo có nút giả lập ngân hàng báo đã nhận tiền.')
  await beat(3)
  if (BAO_VE) {
    await type(page.getByLabel('Số tiền giả lập'), '1000000')
    await clickToast(btn('Giả lập đã chuyển khoản'), 'Trả thiếu')
    await expectText('Đã trả một phần')
    await cap('<b>Ca lỗi:</b> chuyển thiếu, chỉ 1.000.000 ₫. Hóa đơn ghi "Đã trả một phần", giường <b>chưa</b> được giữ. A chuyển nốt phần còn lại.')
    await beat(4)
  }
  await click(btn('Giả lập đã chuyển khoản'), 2)
  await expectText('Bạn giữ giường DOM_A-101 / B2')
  await cap('Sau khi trả: <b>"Đã thanh toán — Bạn giữ giường DOM_A-101 / B2"</b>.')
  await beat(5)
}

async function buoc2b() {
  await buoc('2b', 'Điểm uy tín: ghi vi phạm, chặn đăng ký',
    'Tab quản lý: <b>Vận hành → Sinh viên</b> → hồ sơ <b>IA190002</b> (sinh viên E, đang 100 điểm).')
  await go(`${QL}/`)
  await menu('Sinh viên')
  await type(page.getByPlaceholder(/MSSV|Tìm/).first(), 'IA190002')
  await page.keyboard.press('Enter')
  await beat(2)
  await click(page.getByText('IA190002', { exact: true }).first(), 2.5)
  await expectText('100 / 100')
  await cap('Khung <b>Điểm uy tín</b>: <b>100 / 100</b>. Ghi vi phạm ngày 02/11/2026, 10 điểm.')
  await beat(3)
  await click(btn('Ghi vi phạm'), 1.5)
  const d = topDialog()
  await click(d.getByPlaceholder(/ngày|Chọn/i).first(), 1)
  // Lịch mở ở tháng của giờ thật: lùi tới tháng 11/2026.
  for (let i = 0; i < 24 && !(await page.locator('td[title="2026-11-02"]').isVisible()); i++) {
    await page.locator('.ant-picker-dropdown:visible .ant-picker-header-prev-btn').click()
    await beat(0.4)
  }
  await click(page.locator('td[title="2026-11-02"]').first(), 1)
  await type(d.getByRole('textbox').last(), 'Phơi quần áo ở hành lang sau khi đã được nhắc')
  await type(d.getByRole('spinbutton').first(), '10')
  await click(btn('Ghi', d), 2.5)
  await expectText('90 / 100')
  await cap('Điểm còn <b>90 / 100</b>, nhãn xanh "Đủ điểm đăng ký (tối thiểu 50)", một dòng "Đang tính". Giờ demo vẫn 03/11.')
  await beat(6)

  await cap('Tab sinh viên: A đăng xuất, sinh viên D <b>IA170012</b> (45 điểm, 2 vi phạm) đăng nhập.')
  await go(`${SV}/student`)
  await click(btn('Đăng xuất'), 1.5)
  await dangNhapSinhVien('IA170012', 'sv012@demo.campusstay.local')
  await click(page.getByRole('menuitem', { name: 'Trang chủ' }).or(page.getByRole('link', { name: 'Trang chủ' })).first(), 2.5)
  await expectText('45 / 100')
  await cap('Trang chủ: <b>45 / 100</b>, "Điểm của bạn dưới mức tối thiểu 50 nên chưa đăng ký được KTX", 2 vi phạm.')
  await beat(6)
  await click(page.getByRole('menuitem', { name: 'Đăng ký phòng' }).or(page.getByRole('link', { name: 'Đăng ký phòng' })).first(), 2.5)
  await cap('Màn đăng ký: dải đỏ "Điểm uy tín của bạn là 45, dưới mức tối thiểu 50…", nút <b>Gia hạn</b> bị mờ.')
  await beat(6)
}

// ---------- bước chỉ có trong kịch bản bảo vệ (module làm sau bản 3.0) ----------

async function duBao() {
  await buoc('1b', 'Dự báo kỳ tới từ các kỳ trước',
    'Menu <b>Tiền → Dự báo kỳ tới</b>. Số do công thức tính từ các kỳ trước; AI chỉ viết nhận xét. Năm kỳ đầu là số giả lập.')
  await menu('Dự báo kỳ tới')
  await expectText('131.300.000')
  await cap('Spring2027 dự kiến <b>65 người trên 200 giường (32,5%)</b>, tiền phòng <b>131.300.000 ₫</b>.')
  await beat(6)
  await page.getByText('Chấm lại các kỳ cũ').scrollIntoViewIfNeeded()
  await cap('Hệ thống <b>tự chấm lại</b>: chạy công thức cho từng kỳ cũ rồi so với số thật, lệch trung bình 2,9 điểm phần trăm.')
  await beat(6)
}

async function suaChua() {
  await buoc('2b', 'Báo hỏng, tự giao người đang trực',
    'Sinh viên A <b>AI180001</b> đăng nhập bằng mã OTP gửi qua email, mở <b>Phòng của tôi</b> → <b>Báo hư hỏng</b>.')
  // Làm trước khi gia hạn: ở các bản trước 23/12, gia hạn xong thì Phòng của tôi chuyển sang kỳ sau và mất nút báo hỏng.
  await dangNhapSinhVien('AI180001', 'sv001@demo.campusstay.local')
  await click(page.getByRole('menuitem', { name: 'Phòng của tôi' }).or(page.getByRole('link', { name: 'Phòng của tôi' })).first(), 2)
  await click(btn('Báo hư hỏng'), 1.5)
  const d = dialog('Báo hư hỏng')
  await click(d.getByText('Điện', { exact: true }), 0.5)
  await type(d.getByLabel('Mô tả hư hỏng'), 'Quạt trần kêu to khi bật số cao')
  await click(d.getByText('Cho phép cán bộ vào phòng'), 0.5)
  await click(btn('Gửi phiếu', d), 2)
  const card = page.locator('.ant-card').filter({ hasText: 'Sửa chữa' }).first()
  const ma = (await card.locator('[data-testid^=ticket-]').first().innerText()).match(/^\S+/)[0]
  await cap(`Phiếu <b>${ma}</b> đã gửi. Tab quản lý: <b>Vận hành → Sửa chữa</b>.`)
  await beat(3)
  await go(`${QL}/`)
  await menu('Sửa chữa')
  await click(page.getByRole('button', { name: ma, exact: true }), 2)
  await expectText('quay@campusstay.test')
  await cap('Phiếu <b>tự giao</b> cho nhân viên phụ trách tòa A <b>đang trong ca trực</b> và ít việc nhất.')
  await beat(5)
  await click(btn('Nhận việc'), 1.5) // tài khoản quản lý nhận thay để không phải đăng nhập thêm một vai
  await click(btn('Đã sửa xong'), 1)
  const x = dialog('Kết quả sửa chữa')
  await type(x.getByRole('textbox').first(), 'Đã siết lại cánh quạt, chạy êm')
  await click(btn('Lưu', x), 2)
  await cap('Báo sửa xong. Sinh viên <b>xác nhận</b> thì phiếu mới đóng; quá 3 ngày không trả lời thì hệ thống tự đóng.')
  await beat(3)
  await go(`${SV}/student/room`)
  await click(page.getByText(ma).first(), 1.5)
  await click(btn('Chưa sửa xong'), 1)
  await type(page.getByLabel('Điều chưa ổn'), 'Bật số cao vẫn còn kêu')
  await click(btn('Gửi'), 2)
  await cap('<b>Ca lỗi:</b> sinh viên bấm <b>Chưa sửa xong</b>, phiếu mở lại cho đúng người đang giữ. Quản lý sửa lần hai.')
  await beat(3)
  await go(`${QL}/`)
  await menu('Sửa chữa')
  await click(page.getByRole('button', { name: ma, exact: true }), 2)
  await click(btn('Đã sửa xong'), 1)
  await type(dialog('Kết quả sửa chữa').getByRole('textbox').first(), 'Đã thay bạc đạn')
  await click(btn('Lưu', dialog('Kết quả sửa chữa')), 2)
  await go(`${SV}/student/room`)
  await click(page.getByText(ma).first(), 1.5)
  await click(btn('Đã sửa xong'), 2)
  await expectText('Sinh viên xác nhận đã sửa')
  await beat(4)
  await page.keyboard.press('Escape')
  await beat(0.8)
}

async function diemThap() {
  await buoc('2c', 'Ngoại lệ: điểm uy tín thấp thì không đăng ký được',
    'Sinh viên D <b>IA170012</b> có 45 điểm vì hai vi phạm, dưới mức tối thiểu 50.')
  await click(btn('Đăng xuất'), 1.5)
  await dangNhapSinhVien('IA170012', 'sv012@demo.campusstay.local')
  await go(`${SV}/student/registration`)
  await expectText('dưới mức tối thiểu 50')
  await cap('Dải đỏ nêu lý do, nút <b>Gia hạn</b> bị mờ. Quy tắc nằm ở máy chủ nên không lách bằng cách gọi API được.')
  await beat(6)
}

async function doiSoat() {
  await buoc('2d', 'Đối soát với sao kê ngân hàng',
    'Tab quản lý: <b>Tiền → Thanh toán</b> → tab <b>Đối soát</b>. Sao kê là tệp giả lập.')
  await go(`${QL}/`)
  await menu('Thanh toán')
  await click(page.getByRole('tab', { name: 'Đối soát' }), 1.5)
  for (const [ten, ngay] of [['Từ ngày', '31/10/2026'], ['Đến ngày', '02/11/2026']]) {
    const o = page.getByLabel(ten)
    await click(o, 0.3)
    await o.fill(ngay)
    await page.keyboard.press('Enter')
    await beat(0.5)
  }
  await page.locator('input[type=file]').first().setInputFiles(join(REPO, 'docs/demo/du-lieu-14-canh/sao-ke-gia-lap.csv'))
  await beat(1)
  await click(btn('Đối soát'), 2)
  await expectText('Khớp 39 · Thiếu trong hệ thống 1 · Không có ở ngân hàng 1 · Lệch tiền 1')
  await cap('<b>Khớp 39</b>, còn ba chỗ lệch: một khoản hệ thống <b>chưa ghi</b>, một khoản ghi tay <b>không có ở ngân hàng</b>, một khoản <b>lệch tiền</b>.')
  await beat(8)
  await click(btn('Ghi vào hóa đơn'), 1.5)
  await clickToast(btn('Ghi', dialog('Ghi khoản tiền vào hóa đơn')), 'Đã ghi khoản tiền vào hóa đơn')
  await cap('Khoản hệ thống chưa ghi được đưa vào đúng hóa đơn theo mã trong nội dung chuyển khoản.')
  await beat(3)
}

async function kiemTraPhong() {
  await buoc('2e', 'Kiểm tra phòng theo lịch',
    'Menu <b>Vận hành → Kiểm tra phòng</b>, mở đợt của tòa A. Mỗi phòng hiện đúng đồ đạc trong sổ tài sản.')
  await go(`${QL}/`)
  await menu('Kiểm tra phòng')
  await click(btn('KP-000001'), 2)
  await click(btn('Kiểm', page.locator('.ant-list-item').filter({ hasText: 'DOM_A-102' })), 2)
  const d = page.locator('.ant-drawer').filter({ hasText: 'Kiểm phòng DOM_A-102' })
  await click(d.getByRole('radiogroup', { name: 'Tình trạng Rèm', exact: true }).getByText('Hỏng'), 0.8)
  await type(d.getByPlaceholder('Ghi chú (bắt buộc)').first(), 'Rách một mảng, cần thay')
  await clickToast(btn('Lưu phòng', d), 'mở 1 phiếu sửa chữa')
  await cap('Món hỏng <b>tự thành phiếu sửa chữa</b>, không ai bị trừ tiền.')
  await beat(4)
  await click(btn('Gửi kết quả'), 1.5)
  await cap('<b>Ca lỗi:</b> gửi khi còn phòng chưa kiểm. Hệ thống hỏi lại rồi mở <b>đợt kiểm bù</b>.')
  await beat(4)
  await clickToast(btn('Vẫn gửi'), 'mở đợt kiểm bù')
}

/** Từ tab quản lý trở lại phiên của sinh viên A. */
const veSinhVien = () => go(`${SV}/student`)

async function doiPhongTheoDon() {
  await buoc('2f', 'Đơn đổi phòng: duyệt hoán đổi, từ chối một đơn',
    'Menu <b>Vận hành → Đổi phòng</b>. Hai sinh viên đã đồng ý đổi giường cho nhau, chờ quản lý.')
  await menu('Đổi phòng')
  await click(page.locator('tr').filter({ hasText: 'SE170020' }).getByRole('button').first(), 2)
  await click(btn('Duyệt'), 1.5)
  await clickToast(btn('Duyệt và hoán đổi'), 'Đã duyệt đơn và đổi giường')
  await page.keyboard.press('Escape')
  await beat(1.5)
  await cap('<b>Ca lỗi:</b> đơn xin sang phòng máy lạnh bị <b>từ chối</b>; bắt buộc ghi lý do, sinh viên đọc được.')
  await click(page.locator('tr').filter({ hasText: 'GD190018' }).getByRole('button').first(), 2)
  await click(btn('Từ chối'), 1)
  await type(page.getByLabel('Lý do từ chối'), 'Hết phòng 4 người máy lạnh cho nữ trong kỳ này')
  await clickToast(btn('Gửi từ chối'), 'Đã từ chối đơn')
  await page.keyboard.press('Escape')
  await beat(1.5)
}

/** Sinh viên đang đăng nhập giữ một chỗ, dừng ở màn mã QR. */
async function giuCho(loaiPhong) {
  await click(page.getByRole('menuitem', { name: 'Đăng ký phòng' }).or(page.getByRole('link', { name: 'Đăng ký phòng' })).first(), 2.5)
  const card = page.locator('.ant-card, .ant-list-item, tr').filter({ hasText: loaiPhong }).first()
  await click(btn('Giữ chỗ', card), 1.5)
  const d = dialog('Giữ chỗ')
  await click(d.getByText('Không theo nhóm'), 0.8)
  await click(btn('Giữ chỗ', d), 3)
}

async function buoc3() {
  await buoc(3, 'Sinh viên B đăng ký mới, giữ chỗ, chuyển khoản',
    'Tab quản lý: tua <b>3 ngày</b> sang đợt đăng ký mới. Báo cáo tua: các việc hệ thống tự làm khi tới hạn.')
  await go(`${QL}/`)
  await tua(3, 4)
  await expectText('Giờ demo: 06/11/2026')
  if (BAO_VE) {
    await cap('Giờ demo <b>06/11</b>. Sinh viên E <b>AI170036</b> giữ chỗ rồi <b>không trả tiền</b>. Kết quả xem ở cảnh ngày 01/12.')
    await go(`${SV}/student`)
    await click(btn('Đăng xuất'), 1.5)
    await dangNhapSinhVien('AI170036', 'sv036@demo.campusstay.local')
    await giuCho('Phòng 6 người có điều hòa')
    await expectText('Nội dung chuyển khoản')
    await beat(3)
  }
  await cap('Tab sinh viên: đăng xuất, sinh viên B <b>SE200035</b> đăng nhập.')
  await beat(2)
  await go(`${SV}/student`)
  await click(btn('Đăng xuất'), 1.5)
  await dangNhapSinhVien('SE200035', 'sv035@demo.campusstay.local')
  await cap('"Đợt đăng ký mới". B chọn <b>Phòng 6 người có điều hòa</b> → <b>Giữ chỗ</b> → <b>Không theo nhóm</b>.')
  await beat(3)
  await giuCho('Phòng 6 người có điều hòa')
  await cap('Có mã QR, nội dung chuyển khoản và <b>đếm ngược hạn giữ chỗ</b>. Hóa đơn 2.000.000 ₫.')
  await beat(5)
  await click(btn('Giả lập đã chuyển khoản'), 2)
  await expectText('chờ xếp phòng')
  await cap('Trả xong: <b>"Đã thanh toán, chờ xếp phòng"</b>.')
  await beat(5)
}

async function buoc4() {
  await buoc(4, 'Chống bán vượt suất',
    '20 sinh viên giành 5 suất cùng lúc thì đúng 5 người được; một người bấm 5 lần chỉ có 1 đơn. ' +
    'Kiểm chứng bằng test <b>ConcurrencyIT.twentyStudents_fiveSlots_exactlyFiveWin</b>.')
  await beat(8)
}

async function buoc5() {
  await buoc(5, 'Xếp phòng theo điểm hợp nhau',
    'Tab quản lý: <b>Kỳ học → Spring2027 → tab Xếp phòng</b> → <b>Xem trước</b>.')
  await go(`${QL}/`)
  await menu('Kỳ học')
  await click(page.getByRole('link', { name: 'Spring2027' }).or(page.getByText('Spring2027', { exact: true })).first(), 1.5)
  await click(page.getByRole('tab', { name: 'Xếp phòng' }), 2)
  await click(btn('Xem trước'), 3)
  await expectText('7 ngoại lệ')
  await cap('Lần 1: <b>34 sẽ xếp, 7 ngoại lệ</b> (nhóm 7 nam GRP7MX không vừa phòng nào). Bấm phòng DOM_A-102 xem điểm hợp nhau.')
  await beat(5)
  await click(page.getByText('DOM_A-102').first(), 2.5)
  await expectText('46.5')
  await cap('Ngăn chi tiết: "Phòng DOM_A-102 · điểm TB 46.5" và bảng <b>Điểm từng cặp</b>.')
  await beat(5)
  const ai = btn('Giải thích bằng AI')
  await ai.scrollIntoViewIfNeeded()
  await beat(2)
  await cap('<b>Giải thích bằng AI</b>: bản quay này không gắn khóa AI nên màn ghi "Chưa có giải thích của AI". ' +
    'AI chỉ viết lời giải thích cho quản lý đọc, <b>không tham gia xếp phòng</b>, nên AI hỏng thì xếp phòng vẫn chạy như thường.')
  await click(ai, 3)
  await beat(6)
  await page.keyboard.press('Escape')
  await beat(1.5)
  await cap('<b>Bỏ bản này</b> → bật <b>Cho phép tách nhóm quá lớn</b> → <b>Xem trước</b> lại.')
  await click(btn('Bỏ bản này'), 2)
  await click(page.getByRole('switch'), 1)
  await click(btn('Xem trước'), 3)
  await expectText('0 ngoại lệ')
  await cap('Lần 2: <b>41 sẽ xếp, 0 ngoại lệ</b>. Xác nhận xếp phòng.')
  await beat(5)
  await click(btn('Xác nhận xếp phòng'), 1.5)
  await clickToast(btn('Xác nhận', topDialog()), 'Đã xác nhận: tạo 41 booking')
  await cap('<b>"Đã xác nhận: tạo 41 booking, đã gửi email cho sinh viên"</b>.')
  await beat(5)
}

async function nhapCsv(thang, file) {
  await selectOption(page.getByRole('combobox', { name: 'Tháng' }), `Tháng ${thang}`)
  await btn('Tải file CSV').hover()
  await beat(1)
  await page.locator('input[type=file]').first().setInputFiles(join(REPO, 'docs/demo/du-lieu-14-canh', file))
  await beat(3)
}

async function buoc9() {
  await buoc(9, 'Nhập chỉ số điện nước tháng 11',
    'Làm trước khi hết kỳ vì sinh viên kỳ Fall vẫn đang ở. Tua <b>25 ngày</b> tới 01/12.')
  await tua(25, 4, BAO_VE ? '1 đơn hết hạn' : undefined)
  await expectText('Giờ demo: 01/12/2026')
  await cap('<b>Chốt điện nước</b> → thẻ "Tháng nhập chỉ số" → tháng <b>11/2026</b> → <b>Mở tháng</b>.')
  await menu('Chốt điện nước')
  await moThang('11/2026')
  await cap('<b>Chỉ số điện nước</b> → <b>Tải file CSV</b> (file tháng 11).')
  await menu('Chỉ số điện nước')
  if (BAO_VE) {
    await selectOption(page.getByRole('combobox', { name: 'Tháng' }), 'Tháng 11/2026')
    await selectOption(page.getByRole('combobox', { name: 'Tòa' }), 'Tòa A')
    await type(page.getByLabel(/^Điện cuối.* phòng 101$/), '10')
    await type(page.getByLabel(/^Nước cuối.* phòng 101$/), '500')
    await expectText('Chỉ số cuối điện nhỏ hơn chỉ số đầu')
    await cap('<b>Ca lỗi:</b> gõ chỉ số thấp hơn tháng trước. Báo đỏ, nút <b>Lưu</b> bị khóa; máy chủ cũng chặn. Giờ nhập bằng file CSV.')
    await beat(5)
  }
  await nhapCsv('11/2026', 'chi-so-dien-nuoc-thang-11-2026.csv')
  await expectText('8/8')
  await cap('"Đã ghi <b>8/8</b> phòng"; mỗi tòa "Đã nhập 4/4 phòng có người ở". Chưa tính tiền: điện nước tính một lần khi hết kỳ.')
  await beat(6)
  await click(btn('Đóng', dialog('Kết quả tải file CSV')), 2.5)
  await selectOption(page.getByRole('combobox', { name: 'Tòa' }), 'Tòa B')
  await beat(3)
}

async function moThang(thang) {
  const card = page.locator('.ant-card').filter({ hasText: 'Tháng nhập chỉ số' }).first()
  await card.scrollIntoViewIfNeeded()
  const picker = card.locator('input').first()
  await click(picker, 0.8)
  await picker.fill(thang)
  await page.keyboard.press('Enter')
  await beat(1)
  await click(btn('Mở tháng', card), 3)
}

async function buoc6() {
  await buoc(6, 'Sang kỳ mới, nhận phòng tại quầy',
    'Tua <b>34 ngày</b> tới 04/01/2027. Báo cáo tác vụ: Fall2026 đã đóng, Spring2027 đang diễn ra, 1 sinh viên ở lại đúng giường được chuyển kỳ (A), 29 đơn quá hạn trả phòng.')
  await tua(34, 9)
  await expectText('Giờ demo: 04/01/2027')
  await cap('<b>Quầy KTX</b> → tìm <b>SE200035</b> (DOM_A-303 / B4, "Đã xếp, chưa nhận phòng") → <b>Check-in</b>.')
  await menu('Quầy KTX')
  await type(page.getByPlaceholder('MSSV hoặc họ tên'), 'SE200035')
  await page.keyboard.press('Enter')
  await beat(2.5)
  await click(btn('Check-in'), 2)
  await cap('Biên bản nhận phòng: <b>Tất cả Tốt</b>, thêm 1 ảnh → <b>Xác nhận nhận phòng</b>.')
  const d = topDialog()
  await click(d.getByText('Tất cả Tốt', { exact: true }).first(), 1.5)
  await d.locator('.ant-upload-picture-card-wrapper input[type=file]').setInputFiles(PHOTO)
  await beat(2.5)
  await clickToast(btn('Xác nhận nhận phòng', d), 'Đã nhận phòng')
  await cap('Thông báo "Đã nhận phòng", trạng thái <b>Đang ở</b>.')
  await beat(5)
}

async function buoc6b() {
  await buoc('6b', 'Tính và phát hành tiền điện nước kỳ Fall2026',
    '<b>Tổng quan</b> → Việc hôm nay "Điện nước kỳ Fall2026 chưa phát hành" → <b>Mở</b>.')
  await menu('Tổng quan')
  const row = page.locator('.ant-list-item').filter({ hasText: 'Điện nước kỳ Fall2026' }).first()
  await beat(2)
  await click(btn('Mở', row), 2)
  await cap('Mở tháng <b>12/2026</b>, nhập file CSV tháng 12.')
  await moThang('12/2026')
  await menu('Chỉ số điện nước')
  await nhapCsv('12/2026', 'chi-so-dien-nuoc-thang-12-2026.csv')
  await expectText('8/8')
  await beat(3)
  await click(btn('Đóng', dialog('Kết quả tải file CSV')), 1.5)
  await cap('Thẻ <b>Điện nước theo kỳ</b> → Fall2026 → <b>Mở đợt tính</b> → <b>Xem trước</b>.')
  await menu('Chốt điện nước')
  await click(page.getByRole('tab', { name: 'Điện nước theo kỳ' }), 1.5)
  const card = page.locator('.ant-card').filter({ hasText: 'Điện nước theo kỳ' }).first()
  await card.scrollIntoViewIfNeeded()
  const combo = card.getByRole('combobox').first()
  if (await combo.isVisible().catch(() => false)) await selectOption(combo, 'Fall2026')
  await click(btn('Mở đợt tính', card), 2.5)
  await click(btn('Xem trước'), 3)
  await expectText('12.382.000')
  await cap('Xem trước: tổng <b>12.382.000 ₫</b>, <b>8 phòng vượt định mức</b>, 30 hóa đơn. Bấm phòng DOM_A-101 xem cách chia.')
  await beat(6)
  await click(page.getByText('DOM_A-101').first(), 2.5)
  await expectText('92.044')
  await cap('DOM_A-101: sinh viên đổi phòng giữa kỳ <b>GD200003</b> ở <b>38 đêm</b>, trả <b>92.044 ₫</b>. Chia theo số đêm, tổng khớp từng đồng.')
  await beat(7)
  await page.keyboard.press('Escape')
  await beat(1)
  await click(btn('Phát hành'), 1.5)
  await clickToast(page.locator('.ant-popconfirm:visible').getByRole('button').last(), 'Đã phát hành 30 hóa đơn')
  await cap('<b>"Đã phát hành 30 hóa đơn"</b>; mỗi sinh viên nhận email "Hóa đơn điện nước kỳ Fall2026".')
  await beat(5)
}

async function buoc7() {
  await buoc(7, 'Đổi phòng giữa kỳ, thu chênh lệch giá',
    '<b>Kỳ học → Spring2027 → tab Đang ở</b> → dòng SE200035 → <b>Đổi phòng</b>.')
  await menu('Kỳ học')
  await click(page.getByRole('link', { name: 'Spring2027' }).or(page.getByText('Spring2027', { exact: true })).first(), 1.5)
  await click(page.getByRole('tab', { name: 'Đang ở' }), 2.5)
  await selectOption(page.locator('.ant-select').filter({ hasText: 'Lọc trạng thái' }), 'Đang ở')
  const row = page.locator('tr').filter({ hasText: 'SE200035' }).first()
  await click(btn('Đổi phòng', row), 2)
  const d = topDialog()
  await cap('Chọn giường phòng 4 người <b>DOM_A-202 / B1</b>.')
  const combo = d.getByRole('combobox').first()
  await click(combo, 0.5)
  await page.keyboard.type('A-202', { delay: 90 * SPEED })
  await beat(1)
  await click(page.locator('.ant-select-dropdown:visible .ant-select-item-option').filter({ hasText: 'DOM_A-202 / B1' }).first(), 2)
  await expectText('Thu thêm 500.000')
  await cap('<b>"Chênh lệch giá: Thu thêm 500.000 ₫"</b> (hóa đơn hạn 7 ngày). Nhập lý do, lập biên bản nhận phòng ở phòng mới.')
  await beat(5)
  await type(d.getByPlaceholder('Lý do đổi phòng (bắt buộc)'), 'Sinh viên xin chuyển sang phòng 4 người')
  await click(d.getByText('Lập biên bản nhận phòng ở phòng mới'), 1)
  await click(d.getByText('Tất cả Tốt', { exact: true }).first(), 1.5)
  await clickToast(btn('Đổi phòng', d), 'Đã chuyển sang DOM_A-202 / B1')
  await cap('<b>"Đã chuyển sang DOM_A-202 / B1"</b>.')
  await beat(5)
}

async function buoc8() {
  await buoc(8, 'Không đến nhận phòng thì tự hủy',
    'Tua <b>15 ngày</b>. Báo cáo: "Kỳ Spring2027: <b>44 booking không đến nhận phòng</b>, giường được trả lại". Hoàn 0% tiền phòng, KTX không thu cọc.')
  await tua(15, 9)
  await expectText('Giờ demo: 19/01/2027')
}

async function buoc10() {
  await buoc(10, 'Trả phòng quá hạn, quyết toán hư hỏng',
    '<b>Quầy KTX</b> → tìm <b>MC170004</b> (sinh viên C, "Quá hạn trả phòng") → <b>Check-out</b>.')
  await menu('Quầy KTX')
  await type(page.getByPlaceholder('MSSV hoặc họ tên'), 'MC170004')
  await page.keyboard.press('Enter')
  await beat(2.5)
  await click(btn('Check-out'), 2)
  const d = topDialog()
  await cap('<b>Tất cả Tốt</b>, riêng <b>Đèn trần</b> chọn <b>Mất</b>. Đơn quá hạn nên bắt buộc một ảnh và lý do ≥ 20 ký tự.')
  await click(d.getByText('Tất cả Tốt', { exact: true }).first(), 1.5)
  const den = d.locator('tr, .ant-list-item, .ant-form-item').filter({ hasText: 'Đèn trần' }).first()
  await den.scrollIntoViewIfNeeded()
  await click(den.getByText('Mất', { exact: true }), 1.5)
  await d.locator('.ant-upload-picture-card-wrapper input[type=file]').setInputFiles(PHOTO)
  await beat(2)
  await type(d.getByPlaceholder(/Lý do trả phòng hộ/), 'Sinh viên trả phòng trễ, đèn trần bị mất khi kiểm tra')
  const ok = page.locator('.ant-modal-footer:visible .ant-btn-primary').last()
  await click(ok, 3)
  await expectText('567.000')
  await page.getByText('567.000').first().scrollIntoViewIfNeeded()
  await page.mouse.wheel(0, 250)
  await cap('Bảng kê: hư hỏng <b>75.000 ₫</b>, ở quá hạn 18 ngày <b>567.000 ₫</b>, "Điện nước tính sau khi kết thúc kỳ", hoàn 0.')
  await beat(8)
  console.log(`  nút xác nhận: ${await ok.innerText()}`)
  await click(ok, 3)
  await cap('Sinh viên đồng ý bảng kê trên app Android, hoặc quá 3 ngày thì hệ thống tự quyết toán. Bản quay này tua <b>3 ngày</b> (cách b).')
  await beat(3)
  await tua(3, 6)
  await cap('Báo cáo: "1 lượt trả phòng được tự quyết toán": hóa đơn đèn <b>75.000 ₫</b> và quá hạn <b>567.000 ₫</b>; hóa đơn điện nước Fall2026 <b>691.500 ₫</b> vẫn còn nợ.')
  await beat(6)
}

async function buoc11() {
  await buoc(11, 'Tổng quan sau một kỳ',
    '<b>Tổng quan</b>, kỳ Spring2027.')
  await menu('Tổng quan')
  await selectOption(page.getByRole('combobox', { name: 'Kỳ' }), 'Spring2027')
  await expectText('88.800.000')
  await cap('Lấp đầy <b>2 đang ở</b>. Tiền thu <b>88.800.000 ₫</b> = 84.300.000 + 2.000.000 của B + 2.500.000 gia hạn của A.')
  await beat(7)
  await page.mouse.wheel(0, 500)
  await cap(BAO_VE ? 'Việc hôm nay: <b>30 hóa đơn quá hạn</b>, là tiền điện nước kỳ trước chưa trả.'
    : 'Công nợ: <b>SE200035 500.000 ₫ quá hạn 11 ngày</b> (chênh lệch đổi phòng). Việc hôm nay: <b>31 hóa đơn quá hạn</b>.')
  if (BAO_VE) await page.locator('.ant-list-item, li, tr').filter({ hasText: /^30\s*Hóa đơn quá hạn/ }).first().waitFor()
  await beat(7)
  await click(page.getByRole('button', { name: 'Xem tất cả' }).or(page.getByRole('link', { name: 'Xem tất cả' })).first(), 2.5)
  await cap('Trang <b>Công nợ</b> → <b>Xuất CSV</b>: file có BOM, mở bằng Excel đúng tiếng Việt.')
  const dl = page.waitForEvent('download')
  await click(page.getByRole('button', { name: /Xuất CSV/ }), 1)
  await (await dl).saveAs(join(OUT, 'cong-no.csv'))
  await beat(4)
}

/** Chờ đúng lượt kiểm vừa bấm: dải "Đạt" của lượt trước vẫn còn trên màn hình trong lúc lượt này chạy. */
async function kiemNhatKy(ketQua) {
  const xong = page.waitForResponse((r) => r.url().endsWith('/audit-log/check') && r.request().method() === 'POST')
  await click(btn('Kiểm tra toàn vẹn'), 0)
  await xong
  await expectText(ketQua)
  await beat(3)
}

async function buoc12() {
  await buoc(12, 'Nhật ký kiểm toán phát hiện sửa lén',
    'Menu <b>Hệ thống → Nhật ký kiểm toán</b> → <b>Kiểm tra toàn vẹn</b>.')
  await menu('Nhật ký kiểm toán')
  await kiemNhatKy('Đạt')
  await cap('Lần 1: dải xanh <b>"Đạt"</b>. Giờ đóng vai người có quyền quản trị database, sửa lén dòng "Tải ảnh lên" đầu tiên bằng <code>docs/demo/sua-len-nhat-ky.sql</code>.')
  await beat(6)
  psql('sua-len-nhat-ky.sql')
  await cap('Đã sửa thẳng trong database (UPDATE 1). Bấm <b>Kiểm tra toàn vẹn</b> lại.')
  await beat(3)
  await kiemNhatKy('bị sửa')
  await cap('Dải đỏ: <b>"nội dung bị sửa ở dòng …"</b>, chỉ đúng dòng "Tải ảnh lên" của ảnh nhận phòng lúc check-in.')
  await beat(5)
  await click(page.getByRole('link', { name: /Xem dòng/ }).first(), 3)
  await beat(4)
  await cap('<b>Tổng quan</b> có việc "Nhật ký kiểm toán bị sửa".')
  await menu('Tổng quan')
  await expectText('Nhật ký kiểm toán bị sửa')
  await beat(5)
  await cap('Khôi phục bằng <code>docs/demo/khoi-phuc-nhat-ky.sql</code> rồi kiểm tra lại.')
  psql('khoi-phuc-nhat-ky.sql')
  await menu('Nhật ký kiểm toán')
  await kiemNhatKy('Đạt')
  await cap('Xanh lại: <b>"Đạt"</b>. Giới hạn: người có quyền quản trị database vẫn tính lại được cả chuỗi; gửi mã băm ra ngoài là hướng phát triển.')
  await beat(8)
  await cap('Hết kịch bản demo. CampusStay FPT, SEP490.')
  await beat(3)
}

// ---------- chạy ----------

const PHOTO = join(OUT, 'anh-bien-ban.jpg')
const STEPS = BAO_VE
  ? [buoc1, duBao, suaChua, kiemTraPhong, veSinhVien, buoc2, diemThap, doiSoat, doiPhongTheoDon, buoc3, buoc5, buoc9, buoc6, buoc6b, buoc8, buoc10, buoc11, buoc12]
  : [buoc1, buoc2, buoc2b, buoc3, buoc4, buoc5, buoc9, buoc6, buoc6b, buoc7, buoc8, buoc10, buoc11, buoc12]

mkdirSync(OUT, { recursive: true })
const RAW = join(OUT, 'raw')
rmSync(RAW, { recursive: true, force: true })
rmSync(join(OUT, 'loi.png'), { force: true })
execFileSync(ffmpeg, ['-y', '-loglevel', 'error', '-f', 'lavfi', '-i', 'testsrc2=size=1280x960', '-frames:v', '1', PHOTO])

const browser = await chromium.launch({ headless: process.env.HEADED ? false : true })
const context = await browser.newContext({ viewport: SIZE, recordVideo: { dir: RAW, size: SIZE }, locale: 'vi-VN', acceptDownloads: true })
context.setDefaultTimeout(20_000)
page = await context.newPage()
await page.exposeFunction('__csCaption', () => caption)
await page.addInitScript(OVERLAY)

let failed
try {
  for (const s of STEPS) await s()
} catch (e) {
  failed = e
  console.error(e)
  await page.screenshot({ path: join(OUT, 'loi.png') }).catch(() => {})
}
const total = (Date.now() - t0) / 1000 // video dừng khi đóng context
await context.close()
await browser.close()

const webm = join(RAW, readdirSync(RAW).find((f) => f.endsWith('.webm')))
const mp4 = join(OUT, 'campusstay-demo.mp4')
console.log('Chuyển sang MP4...')
execFileSync(ffmpeg, ['-y', '-loglevel', 'error', '-i', webm, '-c:v', 'libx264', '-preset', 'medium', '-crf', '23', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', mp4])
rmSync(RAW, { recursive: true, force: true })

// Ảnh trích: mỗi bước một ảnh, lấy ngay trước khi sang bước sau.
const frames = join(OUT, 'anh-trich')
rmSync(frames, { recursive: true, force: true })
mkdirSync(frames)
marks.forEach((m, i) => {
  const end = (marks[i + 1]?.giay ?? total) - 1.5
  execFileSync(ffmpeg, ['-y', '-loglevel', 'error', '-ss', String(Math.max(m.giay + 5, end)), '-i', mp4, '-frames:v', '1',
    join(frames, `buoc-${String(i + 1).padStart(2, '0')}-${m.buoc}.png`)])
})
const chapters = marks.map((m) => `${new Date(m.giay * 1000).toISOString().slice(14, 19)} Bước ${m.buoc}: ${m.tieuDe}`).join('\n')
writeFileSync(join(OUT, 'muc-luc.txt'), chapters + '\n')
console.log(`\n${chapters}\n\nVideo: ${mp4} (${(total / 60).toFixed(1)} phút)`)
if (failed) process.exit(1)
