// Chỉ chạy đúng với mã 54cd9bd và dữ liệu mẫu cũ (sv001 là AI180001). Kịch bản hiện tại: chay-thu-4-sinh-vien.mjs.
// Chạy thử tự động docs/demo/kich-ban-bao-ve.md: mỗi sinh viên một tab như lúc trình bày, dừng ở chỗ đầu tiên sai chữ.
// Cách chạy và biến môi trường: scripts/demo-video/README.md.
import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright'

const REPO = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const WEB = process.env.WEB ?? 'http://localhost:5173'
const MAILPIT = process.env.MAILPIT ?? 'http://localhost:8025'
const PG = process.env.PG_CONTAINER ?? 'campusstayfpt-postgres-1'
const DB = process.env.PG_DB ?? 'campusstay_baove'
const PASSWORD = process.env.MANAGER_PASSWORD ?? 'Admin@123'
const OUT = resolve(process.env.OUT ?? join(REPO, 'docs/demo/video'))
const TU = Number(process.env.TU_CANH ?? 1) // chạy tiếp từ cảnh này trên dữ liệu của lần chạy trước
const DEN = Number(process.env.DEN_CANH ?? 99)
const PHIEN = join(OUT, 'phien.json') // phiên đăng nhập của từng tab, để chạy tiếp mà không xin mã lại
const ANH = join(OUT, 'anh-bien-ban.png')

const SINH_VIEN = {
  A: ['AI180001', 'sv001'], D: ['IA170012', 'sv012'], F: ['IA200027', 'sv027'],
  E: ['IA180037', 'sv037'], B: ['SE200035', 'sv035'],
}

mkdirSync(OUT, { recursive: true })
writeFileSync(ANH, Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64'))
const browser = await chromium.launch({ channel: process.env.CHANNEL, headless: !process.env.HEADED })
const context = await browser.newContext({ viewport: { width: 1366, height: 768 }, locale: 'vi-VN', acceptDownloads: true })
context.setDefaultTimeout(8_000)
const phien = TU > 1 && existsSync(PHIEN) ? JSON.parse(readFileSync(PHIEN, 'utf8')) : {}
const tabs = {}
let page
let dem = { bam: 0, go: 0 }

// ---------- thao tác ----------

const btn = (name, scope = page) =>
  scope.getByRole('button', { name: name instanceof RegExp ? name : new RegExp(`^(loading )?${name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}$`) }).last()
const hop = (name) => page.getByRole('dialog').filter({ hasText: name, visible: true }).last()
const dong = (text) => page.locator('tr').filter({ hasText: text, visible: true }).first()
const thay = (text, timeout = 8_000) => page.getByText(text).filter({ visible: true }).first().waitFor({ timeout })
let tu = Date.now()
const ghi = (text) => console.log(`    [${Math.round((Date.now() - tu) / 1000)}s] ${text}`)

async function bam(loc) {
  dem.bam++
  await loc.click()
  await page.waitForTimeout(150)
}

async function go(loc, text) {
  dem.bam++
  dem.go += text.length
  await loc.click()
  await loc.fill(text)
}

async function bamThay(loc, text) {
  const xong = thay(text)
  await bam(loc)
  await xong
}

async function ngay(loc, text) {
  await go(loc, text)
  await page.keyboard.press('Enter')
}

async function chon(combo, text) {
  await bam(combo)
  await bam(page.locator('.ant-select-dropdown:visible .ant-select-item-option').filter({ hasText: text }).first())
}

async function menu(name) {
  await bam(page.getByRole('menuitem', { name, exact: true }))
  await page.waitForLoadState('networkidle')
}

async function dongHop() {
  await page.waitForTimeout(500) // hộp vừa lưu còn đang khép lại
  await bam(page.locator('.ant-drawer-close, .ant-modal-close').filter({ visible: true }).last())
  await page.waitForTimeout(400)
}

/** Sang tab của một người; tab sinh viên được tải lại (F5) như kịch bản dặn. */
async function tab(ten, duong) {
  if (!tabs[ten]) await moTab(ten)
  page = tabs[ten]
  await page.bringToFront() // tab ở nền bị trình duyệt hãm hoạt ảnh, hộp thoại khép rất chậm
  dem.bam++
  if (ten !== 'QL') await page.goto(WEB + (duong ?? '/student'))
  await page.waitForLoadState('networkidle')
}

async function tua(so, ...mongDoi) {
  await tab('QL')
  await bam(btn('Tùy chọn…'))
  await go(hop('Tua thời gian').getByLabel('Số ngày'), String(so))
  await bam(btn('Tua', hop('Tua thời gian')))
  const b = hop('Kết quả chạy tác vụ')
  await b.waitFor({ timeout: 60_000 })
  ghi(`báo cáo tua: ${(await b.innerText()).replaceAll('\n', ' | ')}`)
  for (const m of mongDoi) await b.getByText(m).first().waitFor()
  await bam(btn('OK', b))
}

async function token(ten) {
  if (!tabs[ten]) {
    const dang = page
    await moTab(ten)
    page = dang
    await page.bringToFront()
  }
  return tabs[ten].evaluate(() => sessionStorage.getItem('cs.token'))
}

/** Việc của app điện thoại, gọi đúng API mà app gọi. */
async function api(ten, method, path, body) {
  const form = body instanceof FormData
  const r = await fetch(`${WEB}/api/v1${path}`, {
    method, body: form ? body : body && JSON.stringify(body),
    headers: { Authorization: `Bearer ${await token(ten)}`, ...(form || !body ? {} : { 'Content-Type': 'application/json' }) },
  })
  const text = await r.text()
  if (!r.ok) throw new Error(`${method} ${path}: ${r.status} ${text}`)
  return text ? JSON.parse(text) : null
}

async function moTab(ten) {
  tabs[ten] = page = await context.newPage()
  if (phien[ten]) {
    await page.goto(`${WEB}/login`)
    await page.evaluate((s) => Object.entries(s).forEach(([k, v]) => sessionStorage.setItem(k, v)), phien[ten])
    await page.goto(`${WEB}${ten === 'QL' ? '/' : '/student'}`)
  } else {
    await page.goto(`${WEB}/login`)
    if (ten === 'QL') {
      await page.getByRole('tab', { name: 'Nhân viên' }).click()
      await page.getByLabel('Email').fill('manager.tanuyen@fpt.edu.vn')
      await page.getByLabel('Mật khẩu').fill(PASSWORD)
      await btn('Đăng nhập').click()
    } else {
      const [mssv, hopThu] = SINH_VIEN[ten]
      const sau = Date.now() - 2000
      await page.getByRole('tab', { name: 'Sinh viên' }).click()
      await page.getByLabel('MSSV').fill(mssv)
      await btn('Gửi mã').click()
      await page.locator('.ant-otp input').first().click()
      await page.keyboard.type(await otp(`${hopThu}@demo.campusstay.local`, sau))
      await btn('Đăng nhập').click()
    }
    await page.waitForURL((u) => !u.pathname.startsWith('/login'))
    phien[ten] = await page.evaluate(() => ({ ...sessionStorage }))
    writeFileSync(PHIEN, JSON.stringify(phien))
  }
  await page.waitForLoadState('networkidle')
}

async function otp(email, sau) {
  for (let i = 0; i < 40; i++) {
    const r = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:"${email}"`)}&limit=1`)).json()
    const m = r.messages?.[0]
    if (m && new Date(m.Created) >= sau) return (await (await fetch(`${MAILPIT}/api/v1/message/${m.ID}`)).json()).Text.match(/\b(\d{6})\b/)[1]
    await new Promise((ok) => setTimeout(ok, 500))
  }
  throw new Error(`Không thấy mã cho ${email}`)
}

function psql(file) {
  const out = execFileSync('docker', ['exec', '-i', PG, 'psql', '-U', 'campusstay', '-d', DB], { input: readFileSync(join(REPO, 'docs/demo', file)) }).toString()
  if (!out.includes('UPDATE 1')) throw new Error(`${file} không in UPDATE 1`)
}

async function moKy(ten, tabKy) {
  await menu('Kỳ học')
  await bam(page.getByRole('link', { name: ten }).or(page.getByText(ten, { exact: true })).first())
  await bam(page.getByRole('tab', { name: tabKy }))
}

async function giaLap(soTien, ketQua) {
  if (soTien) await go(page.getByLabel('Số tiền giả lập'), String(soTien))
  await bamThay(btn('Giả lập đã chuyển khoản'), ketQua)
}

// ---------- các cảnh ----------

const CANH = {
  async 'Mở đầu'() {
    // Báo hỏng trước tiên: hệ thống giao phiếu mỗi phút một lần, tới cảnh 2 thì phiếu đã có người giữ.
    await tab('A', '/student/room')
    await bam(btn('Báo hư hỏng'))
    const d = hop('Báo hư hỏng')
    await bam(d.getByText('Điện', { exact: true }))
    await bam(d.getByText('Khẩn', { exact: true }))
    await go(d.getByLabel('Mô tả hư hỏng'), 'Quạt trần kêu to')
    await bamThay(btn('Gửi phiếu', d), 'Đã gửi phiếu')
    ghi(`phiếu ${await phieuCuaA()}`)

    await tab('QL')
    await thay('Giờ demo: 03/11/2026')
    await chon(page.getByRole('combobox', { name: 'Kỳ' }), 'Fall2026')
    await thay('15,0%')
  },

  async 'WF-05 Sửa chữa'() {
    const ma = await phieuCuaA()
    await tab('QL')
    await menu('Sửa chữa')
    await nguoiGiu(ma, 'quay@campusstay.test', 90_000)
    await menu('Nhân viên và lịch trực')
    await thay('Đang trực')
    await bam(dong('quay@campusstay.test').getByRole('button').first())
    const d = page.locator('.ant-drawer').filter({ hasText: 'Phiếu sửa chữa đang giữ' })
    ghi((await d.getByText('Phiếu sửa chữa đang giữ').innerText()))
    await chon(d.getByRole('combobox', { name: 'Chuyển cho' }), 'manager.tanuyen')
    await bamThay(btn('Chuyển phiếu', d), /Đã chuyển \d+ phiếu/)
    await chon(d.getByRole('combobox', { name: 'Tòa phụ trách' }), 'DOM_B')
    await bam(d.getByText('Ca trực', { exact: true })) // khép danh sách tòa, nó che nút Lưu tòa
    await bamThay(btn('Lưu tòa', d), 'Đã lưu tòa')
    await go(d.getByLabel('Giờ kết thúc').last(), '15:00')
    await bamThay(btn('Lưu ca tuần này', d), 'Đã lưu ca tuần này')
    await dongHop()

    await menu('Sửa chữa')
    await nguoiGiu(ma, 'manager.tanuyen@fpt.edu.vn')
    await bam(page.getByRole('button', { name: ma, exact: true }))
    await bam(btn('Nhận việc'))
    await bam(btn('Đã sửa xong'))
    await go(hop('Kết quả sửa chữa').getByRole('textbox'), 'Đã siết lại cánh quạt')
    await bamThay(btn('Lưu', hop('Kết quả sửa chữa')), 'Đã báo sinh viên xác nhận')

    await tab('A', '/student/room')
    await bam(page.getByText(ma).first())
    await bam(btn('Chưa sửa xong'))
    await go(page.getByLabel('Điều chưa ổn'), 'Vẫn còn kêu')
    await bam(btn('Gửi'))
    await tab('QL')
    await page.reload()
    await bam(page.getByRole('button', { name: ma, exact: true }))
    await bam(btn('Đã sửa xong'))
    await go(hop('Kết quả sửa chữa').getByRole('textbox'), 'Đã thay bạc đạn')
    await bamThay(btn('Lưu', hop('Kết quả sửa chữa')), 'Đã báo sinh viên xác nhận')
    await dongHop()
    await tab('A', '/student/room')
    await bam(page.getByText(ma).first())
    await bam(btn('Đã sửa xong'))
    await thay('Sinh viên xác nhận đã sửa')
    await dongHop()
  },

  async 'WF-06 Kiểm tra phòng'() {
    await tab('QL')
    await menu('Tài sản phòng')
    await chon(page.getByRole('combobox', { name: 'Tình trạng' }), 'Hỏng')
    await page.waitForTimeout(500)
    await bam(page.locator('[data-testid^=open-]').first())
    await bam(btn('Đổi tình trạng'))
    let d = hop('Tình trạng mới')
    await chon(d.getByRole('combobox', { name: 'Tình trạng mới' }), 'Tốt')
    await go(d.getByLabel('Lý do'), 'Đã thay mới')
    await bam(btn('Lưu', d))
    await page.waitForTimeout(600)
    await dongHop()

    await menu('Kiểm tra phòng')
    await bam(page.getByRole('tab', { name: 'Lịch' }))
    await bam(btn('Tạo lịch'))
    d = hop('Tạo lịch kiểm tra')
    await go(d.getByLabel('Tên lịch'), 'Kiểm tra trước Tết')
    await chon(d.getByRole('combobox', { name: 'Tòa' }), 'DOM_B')
    await ngay(d.getByLabel('Ngày bắt đầu'), '05/11/2026')
    await bamThay(btn('Lưu', d), 'Đã tạo lịch')

    await bam(page.getByRole('tab', { name: 'Đợt kiểm' }))
    await bam(btn('KP-000001'))
    await bam(btn('Kiểm', page.locator('.ant-list-item').filter({ hasText: 'DOM_A-102' })))
    d = page.locator('.ant-drawer').filter({ hasText: 'Kiểm phòng DOM_A-102' })
    await bam(d.getByRole('radiogroup', { name: 'Tình trạng Rèm', exact: true }).getByText('Hỏng'))
    await go(d.getByPlaceholder('Ghi chú (bắt buộc)').first(), 'Rách một mảng')
    await bamThay(btn('Lưu phòng', d), 'mở 1 phiếu sửa chữa')
    await bam(btn('Gửi kết quả'))
    await bamThay(btn('Vẫn gửi'), 'mở đợt kiểm bù')
  },

  async 'WF-01 Mở kỳ, gia hạn'() {
    await tab('QL')
    await menu('Kỳ học')
    await bam(btn('Thêm kỳ'))
    const d = hop('Thêm kỳ học')
    await chon(d.getByLabel('Mùa'), 'Summer')
    await go(d.getByLabel('Năm'), '2027')
    await ngay(d.getByLabel('Ngày bắt đầu kỳ'), '10/05/2027')
    await ngay(d.getByLabel('Ngày kết thúc kỳ'), '31/08/2027')
    await bam(btn('Lưu', d))
    await d.waitFor({ state: 'hidden' })
    await moKy('Summer2027', 'Giá')
    await chon(page.getByRole('main').locator('.ant-select').filter({ hasText: 'Chọn kỳ nguồn' }), 'Spring2027')
    await bam(btn('Chép giá từ kỳ…'))
    await bamThay(page.locator('.ant-popconfirm:visible').getByRole('button').last(), 'Đã chép 3 mức giá')

    await tab('D', '/student/registration')
    await thay('dưới mức tối thiểu 50')
    await tab('A', '/student/registration')
    await bam(btn('Gia hạn'))
    await thay('Nội dung chuyển khoản')
  },

  async 'WF-07 Tiền hệ thống chưa thấy'() {
    await tab('A', '/student/registration')
    await bam(btn('Tôi đã chuyển khoản'))
    let d = hop('Báo đã chuyển khoản')
    await go(d.getByLabel('Số tiền đã chuyển'), '1200000')
    await ngay(d.getByLabel('Ngày chuyển'), '02/11/2026')
    await go(d.getByLabel('Mã giao dịch ngân hàng (nếu có)'), 'DEMO26306002')
    await bamThay(btn('Gửi báo cáo', d), 'Đã báo cho quản lý KTX')

    await tab('QL')
    await menu('Thanh toán')
    await bam(page.getByRole('tab', { name: 'Đối soát' }))
    await ngay(page.getByLabel('Từ ngày'), '31/10/2026')
    await ngay(page.getByLabel('Đến ngày'), '02/11/2026')
    dem.bam += 2
    await page.locator('input[type=file]').first().setInputFiles(join(REPO, 'docs/demo/du-lieu-14-canh/sao-ke-gia-lap.csv'))
    await bam(btn('Đối soát'))
    await thay('Khớp 39 · Thiếu trong hệ thống 1 · Không có ở ngân hàng 1 · Lệch tiền 1')
    await bam(btn('Ghi vào hóa đơn'))
    await bamThay(btn('Ghi', hop('Ghi khoản tiền vào hóa đơn')), 'Đã ghi khoản tiền vào hóa đơn')
    await bam(btn('Đóng', dong('Không có ở ngân hàng')))
    d = hop('Đóng chỗ lệch')
    await go(d.getByLabel('Ghi chú'), 'Đã hỏi ngân hàng, khoản này không có')
    await bam(btn('Đóng chỗ lệch', d))
    await d.waitFor({ state: 'hidden' })

    await bam(page.getByRole('tab', { name: 'Sinh viên báo đã chuyển' }))
    await bam(btn('Ghép', dong('AI180001')))
    await bamThay(page.locator('.ant-popconfirm:visible').getByRole('button').last(), 'Đã ghép vào')

    await tab('A', '/student/registration')
    await thay('Đã trả một phần')
    await giaLap(1400000, 'Đã giả lập chuyển khoản')
    await thay('Bạn giữ giường DOM_A-101 / B2')
  },

  async 'WF-08 Đổi chỗ ở, buộc rời'() {
    await tab('F', '/student/room')
    await bam(btn('Đồng ý'))
    await bamThay(btn('Đồng ý hoán đổi'), 'Đã đồng ý, chờ quản lý duyệt')
    await tab('D', '/student/room')
    await bam(btn('Xin đổi phòng'))
    let d = hop('Xin đổi phòng')
    await go(d.getByLabel('Lý do', { exact: true }), 'Em muốn ở gần thang máy')
    await bamThay(btn('Gửi đơn', d), 'Đã gửi đơn')

    await tab('QL')
    await menu('Đổi phòng')
    await bam(dong('IA200027').or(dong('sv027')).getByRole('button').first())
    await bam(btn('Duyệt'))
    await bamThay(btn('Duyệt và hoán đổi'), 'Đã duyệt đơn và đổi giường')
    await dongHop()
    await bam(dong('GD190018').getByRole('button').first())
    await bam(btn('Duyệt'))
    d = hop('Duyệt chuyển phòng')
    await bam(d.getByRole('combobox', { name: 'Giường mới' }))
    ghi(`giường chọn được: ${(await page.locator('.ant-select-dropdown:visible .ant-select-item-option').allInnerTexts()).slice(0, 4).join(' ; ')}`)
    // Phải là phòng đang có người: chọn phòng trống thì cuối kỳ thiếu chỉ số của phòng đó, cảnh 11 không xem trước được.
    await bam(page.locator('.ant-select-dropdown:visible .ant-select-item-option').filter({ hasText: 'DOM_B-104' }).first())
    ghi(await d.locator('.ant-alert').last().innerText())
    await bamThay(btn('Duyệt và chuyển', d), 'Đã duyệt đơn và đổi giường')
    await dongHop()
    await bam(dong('IA170012').getByRole('button').first())
    await bam(btn('Từ chối'))
    await go(page.getByLabel('Lý do từ chối'), 'Bạn đang bị xem xét kỷ luật')
    await bamThay(btn('Gửi từ chối'), 'Đã từ chối đơn')
    await dongHop()

    await menu('Buộc rời')
    ghi(`quyết định có sẵn: ${(await page.locator('[data-testid^=open-]').allInnerTexts()).join(', ')}`)
    await bam(page.locator('[data-testid^=open-]').first())
    await bam(btn('Hủy quyết định'))
    await go(page.getByLabel('Lý do hủy'), 'Đã xét lại, chỉ nhắc nhở')
    await bamThay(btn('Đồng ý hủy'), 'Đã hủy quyết định')
    await bam(btn('Ra quyết định'))
    d = hop('Ra quyết định buộc rời')
    await go(d.getByRole('combobox', { name: 'Sinh viên' }), 'IA170012')
    await bam(page.locator('.ant-select-dropdown:visible .ant-select-item-option').filter({ hasText: 'IA170012' }).first())
    await chon(d.getByRole('combobox', { name: 'Lý do' }), 'Kỷ luật')
    await go(d.getByLabel('Ghi chú cho sinh viên'), 'Vi phạm nội quy hai lần')
    await ngay(d.getByLabel('Phải rời trước hết ngày'), '10/11/2026')
    await bam(btn('Tiếp tục', d))
    await bamThay(btn('Đồng ý ra quyết định'), 'Đã ra quyết định')
    await tab('D', '/student/room')
    await thay('Trả phòng trên app hoặc tại quầy KTX.')
  },

  async 'WF-01 Đăng ký mới theo nhóm'() {
    await tua(3)
    await tab('E', '/student/registration')
    const giuCho = async () => {
      await bam(btn('Giữ chỗ', page.locator('.ant-card').filter({ hasText: 'Phòng 6 người có điều hòa' }).last()))
      return hop('Giữ chỗ')
    }
    let d = await giuCho()
    await bam(d.getByText('Tạo nhóm mới'))
    await bam(btn('Giữ chỗ', d))
    await thay('Nội dung chuyển khoản')
    const nhom = (await page.locator('.ant-card-head-title').filter({ hasText: /^Nhóm/ }).innerText()).match(/[A-Z0-9]{6}/)[0]
    ghi(`mã nhóm ${nhom}`)

    await tab('B', '/student/survey')
    const cau = page.locator('.ant-radio-group')
    for (let i = 0; i < await cau.count(); i++) await bam(cau.nth(i).locator('label').nth(2))
    ghi(`${await cau.count()} câu khảo sát`)
    await bamThay(btn('Lưu câu trả lời'), 'Đã lưu câu trả lời')
    await tab('B', '/student/registration')
    d = await giuCho()
    await bam(d.getByText('Vào nhóm bằng mã'))
    await go(d.getByLabel('Mã nhóm'), nhom)
    await bam(btn('Giữ chỗ', d))
    await thay('Nội dung chuyển khoản')
    await giaLap(null, 'Đã giả lập chuyển khoản') // buổi thật: quét mã QR bằng điện thoại
    await thay('chờ xếp phòng')
  },

  async 'WF-02 Xếp phòng'() {
    await tab('QL')
    await moKy('Spring2027', 'Xếp phòng')
    await bam(btn('Xem trước'))
    await thay('7 ngoại lệ')
    ghi(await page.getByText('7 ngoại lệ').first().innerText())
    await bam(page.getByText('DOM_A-102').first())
    await thay(/điểm TB/)
    ghi(await page.getByText(/Phòng DOM_A-102 · điểm TB/).innerText())
    await bam(btn('Giải thích bằng AI'))
    await page.waitForTimeout(500)
    await dongHop()
    await bam(btn('Xếp tay'))
    const d = hop('Xếp tay')
    await bam(d.getByRole('combobox'))
    await bam(page.locator('.ant-select-dropdown:visible .ant-select-item-option').first())
    await bamThay(btn('Xếp vào giường này', d), /Đã xếp /)
    await thay('Dữ liệu đã thay đổi kể từ lúc xem trước')
    await bam(page.getByRole('switch'))
    await bam(btn(/Chạy lại/))
    await thay('0 ngoại lệ')
    await bam(btn('Xác nhận xếp phòng'))
    await bamThay(btn('Xác nhận', page.getByRole('dialog').filter({ visible: true }).last()), /Đã xác nhận: tạo \d+ booking/)
    ghi(await page.getByText(/Đã xác nhận: tạo \d+ booking/).first().innerText())
  },

  async 'WF-04 Chỉ số; WF-08 trả phòng theo quyết định'() {
    await tua(25, '1 đơn hết hạn')
    await menu('Chốt điện nước')
    await moThang('11/2026')
    await menu('Chỉ số điện nước')
    await chon(page.getByRole('combobox', { name: 'Tháng' }), 'Tháng 11/2026')
    await chon(page.getByRole('combobox', { name: 'Tòa' }), 'Tòa A')
    await go(page.getByLabel(/^Điện cuối.* phòng 101$/), '10')
    await go(page.getByLabel(/^Nước cuối.* phòng 101$/), '500')
    await thay('Chỉ số cuối điện nhỏ hơn chỉ số đầu')
    await nhapCsv('11/2026')

    await menu('Quầy KTX')
    await bam(page.getByRole('tab', { name: 'Cần check-out bắt buộc' }))
    await bam(btn('Check-out', dong('IA170012')))
    const d = hop('Trả phòng (check-out)')
    await d.locator('tr').filter({ hasText: 'Đèn trần' }).waitFor()
    await bam(d.getByText('Tất cả Tốt').first())
    await bam(d.locator('tr').filter({ hasText: 'Đèn trần' }).getByText('Mất', { exact: true }))
    await go(d.getByPlaceholder('Ghi chú biên bản'), 'Mất đèn khi kiểm tra')
    await bam(btn('Tính quyết toán', d))
    await thay('Kỷ luật, chấm dứt dịch vụ')
    ghi((await d.locator('.ant-descriptions').last().innerText()).replaceAll('\n', ' | '))
    await bamThay(btn('Lập biên bản và gửi bảng kê', d), 'Đã gửi bảng kê')
    await viec('Nhập/đổi mã cửa', 'IA170012')
    await go(page.getByPlaceholder('Mã mới, 4–8 chữ số'), '482615')
    await bamThay(btn('Lưu mã'), 'Đã đổi mã')
  },

  async 'WF-03 Nhận phòng, chuyển phòng'() {
    await tua(34, 'quyết toán')
    await menu('Quầy KTX')
    await tim('SE200035')
    await bam(btn('Check-in'))
    let d = hop('Nhận phòng (check-in)')
    await d.locator('tr').filter({ hasText: 'Đèn trần' }).waitFor()
    await bam(d.getByText('Tất cả Tốt').first())
    dem.bam += 2
    await d.locator('.ant-upload-picture-card-wrapper input[type=file]').setInputFiles(ANH)
    await page.waitForTimeout(800)
    await bamThay(btn('Xác nhận nhận phòng', d), 'Đã nhận phòng')
    await moKy('Spring2027', 'Đang ở')
    await chon(page.locator('.ant-select').filter({ hasText: 'Lọc trạng thái' }), 'Đang ở')
    await bam(btn('Đổi phòng', dong('SE200035')))
    d = hop('Đổi phòng')
    await go(d.getByRole('combobox', { name: 'Giường mới' }), 'A-202')
    await bam(page.locator('.ant-select-dropdown:visible .ant-select-item-option').first())
    ghi(await d.locator('.ant-alert').last().innerText())
    await go(d.getByPlaceholder('Lý do đổi phòng (bắt buộc)'), 'Phòng cũ cần sửa')
    // Thiếu biên bản ở phòng mới thì lúc trả phòng không có mốc so, hệ thống không tính tiền hư hỏng (cảnh 12).
    await bam(d.getByText('Lập biên bản nhận phòng ở phòng mới'))
    await d.locator('tr').filter({ hasText: 'Đèn trần' }).waitFor()
    await bam(d.getByText('Tất cả Tốt').first())
    await bamThay(btn('Đổi phòng', d), 'Đã chuyển sang')
  },

  async 'WF-04 Hóa đơn điện nước'() {
    await tab('QL')
    await menu('Chốt điện nước')
    await moThang('12/2026')
    await menu('Chỉ số điện nước')
    await nhapCsv('12/2026')
    await menu('Chốt điện nước')
    await bam(page.getByRole('tab', { name: 'Điện nước theo kỳ' }))
    const card = page.locator('.ant-card').filter({ hasText: 'Điện nước theo kỳ' }).first()
    const combo = card.getByRole('combobox').first()
    if (await combo.isVisible().catch(() => false)) await chon(combo, 'Fall2026')
    await bam(btn('Mở đợt tính', card))
    await bam(btn('Xem trước'))
    await thay(/vượt định mức/)
    await page.waitForTimeout(800)
    ghi((await page.getByRole('main').innerText()).replaceAll('\n', ' | ').slice(0, 900))
    await bam(page.getByText('DOM_A-101').first())
    await thay('GD200003')
    ghi(await dong('GD200003').innerText())
    await dongHop()
    await bam(btn('Phát hành'))
    await bamThay(page.locator('.ant-popconfirm:visible').getByRole('button').last(), /Đã phát hành \d+ hóa đơn/)
    ghi(await page.getByText(/Đã phát hành \d+ hóa đơn/).first().innerText())
    await tab('A', '/student/invoices')
    ghi((await page.getByRole('main').innerText()).replaceAll('\n', ' | ').slice(0, 500))
  },

  async 'WF-03 Trả phòng, khiếu nại, hoàn tiền (có app)'() {
    await tua(15, 'không đến nhận phòng')
    if (process.env.KHONG_APP) return traPhongTaiQuay()
    // Trên điện thoại của B: trả phòng, báo đèn trần mất.
    const stay = (await api('B', 'GET', '/me/stays')).find((s) => s.status === 'CHECKED_IN')
    ghi(`B đang ở ${JSON.stringify({ phong: stay.room ?? stay.roomNumber, id: stay.bookingId })}`)
    await dienThoaiTraPhong(stay.bookingId)
    dem.bam += 12

    await tab('QL')
    await viec('Kiểm tra phòng và đổi mã cửa', 'SE200035')
    let d = page.locator('.ant-drawer').filter({ hasText: 'Kiểm tra trả phòng' })
    await chon(d.locator('.ant-select').last(), 'Lý do khách quan từ nhà trường')
    await bam(btn('Tính bảng kê', d))
    await d.getByText('Bảng kê dự kiến').waitFor()
    ghi((await d.locator('.ant-descriptions').last().innerText()).replaceAll('\n', ' | '))
    await bamThay(btn('Xác nhận kiểm tra', d), 'Đã gửi bảng kê')
    await dongHop()

    await api('B', 'POST', `/me/bookings/${stay.bookingId}/settlement/dispute`, { reason: 'Đèn cháy do chập điện, em đã báo quầy trước khi trả phòng' })
    dem.bam += 4

    await page.reload()
    await viec('Khiếu nại bảng kê', 'SE200035')
    d = page.locator('.ant-drawer').filter({ hasText: 'Bồi thường và khiếu nại' })
    await bam(d.getByText('Miễn', { exact: true }).first())
    await go(d.getByPlaceholder('Lý do (bắt buộc)').first(), 'Chập điện của tòa, không do sinh viên')
    await bam(btn('Quyết định và quyết toán', d))
    await bamThay(btn('Quyết định'), 'Đã quyết định khiếu nại và quyết toán')
    await dongHop()

    await api('B', 'PUT', '/me/refund-account', { bankBin: '970436', accountNo: '0000000000', holderName: 'SINH VIEN MAU' })
    dem.bam += 5
    await menu('Thanh toán')
    await bam(page.getByRole('tab', { name: 'Cần hoàn' }))
    await thay('SE200035')
    ghi(await dong('SE200035').innerText())
    const tai = page.waitForEvent('download')
    await bam(btn('Xuất CSV'))
    await (await tai).saveAs(join(OUT, 'can-hoan.csv'))
    await page.reload()
    await bam(page.getByRole('tab', { name: 'Cần hoàn' }))
    await bam(btn('Ngân hàng trả lại', dong('SE200035')))
    d = hop('Ngân hàng trả lại')
    await go(d.getByRole('textbox').first(), 'Sai tên chủ tài khoản')
    await bamThay(btn('Ghi nhận', d), 'Đã ghi ngân hàng trả lại')
    await bam(btn('Đã hoàn', dong('AI180001')))
    d = hop('Ghi nhận đã hoàn')
    ghi((await d.innerText()).replaceAll('\n', ' | '))
    await go(d.getByLabel('Mã tham chiếu chuyển khoản hoàn'), 'FT27019001')
    await bamThay(btn('Lưu', d), 'Đã ghi nhận hoàn tiền')
  },

  async 'WF-04 Công nợ'() {
    await tab('A', '/student/invoices')
    await bam(page.locator('.ant-card').filter({ hasText: 'Còn phải trả' }).first().getByText('Xem chi tiết và cách trả'))
    await thay('Cách tính điện nước')
    await giaLap(null, 'Đã giả lập chuyển khoản')
    await tab('QL')
    await menu('Công nợ')
    await chon(page.locator('.ant-select').filter({ hasText: 'Còn ở và đã rời' }), 'Đã rời')
    await thay('IA170012')
    ghi((await page.getByRole('main').innerText()).replaceAll('\n', ' | ').slice(0, 700))
    const tai = page.waitForEvent('download')
    await bam(btn('Xuất CSV'))
    await (await tai).saveAs(join(OUT, 'cong-no.csv'))
    await menu('Thanh toán')
    await bam(page.getByRole('tab', { name: 'Hóa đơn' }))
    await go(page.getByLabel('Tìm hóa đơn'), 'IA170012')
    await page.keyboard.press('Enter')
    await page.waitForTimeout(600)
    await bam(dong('IA170012').getByRole('button').first())
    await bam(btn('Xóa nợ'))
    const d = hop('Hóa đơn chưa trả đồng nào')
    await go(d.getByRole('textbox'), 'Đã nhắc ba lần, không liên lạc được')
    await bamThay(btn('Xóa nợ', d), 'Đã xóa nợ')
    await dongHop()
    await menu('Tổng quan')
    await chon(page.getByRole('combobox', { name: 'Kỳ' }), 'Spring2027')
    await page.waitForTimeout(800)
    ghi((await page.getByRole('main').innerText()).replaceAll('\n', ' | ').slice(0, 900))
  },

  async 'Nhật ký kiểm toán'() {
    await tab('QL')
    await menu('Nhật ký kiểm toán')
    await kiemNhatKy('Đạt')
    psql('sua-len-nhat-ky.sql')
    await kiemNhatKy('bị sửa')
    await bam(page.getByRole('link', { name: /Xem dòng/ }).first())
    psql('khoi-phuc-nhat-ky.sql')
    await kiemNhatKy('Đạt')
  },
}

/** Phiếu A vừa báo: thẻ đầu tiên ở "Phòng của tôi". */
async function phieuCuaA() {
  await tab('A', '/student/room')
  return (await page.locator('[data-testid^=ticket-]').first().innerText()).match(/^\S+/)[0]
}

/** Chờ danh sách phiếu ghi đúng người giữ; tải lại trang vì danh sách không tự làm mới. */
async function nguoiGiu(ma, email, toiDa = 8_000) {
  const batDau = Date.now()
  while (!(await dong(ma).innerText()).includes(email)) {
    if (Date.now() - batDau > toiDa) throw new Error(`${ma} chưa do ${email} giữ: ${await dong(ma).innerText()}`)
    await page.waitForTimeout(2000)
    await page.reload()
    await dong(ma).waitFor()
  }
  ghi(`${ma} do ${email} giữ, chờ ${Math.round((Date.now() - batDau) / 1000)} giây`)
}

/** Mở một việc; lọc theo loại vì đầu kỳ có gần 30 việc "Liên hệ sinh viên quá hạn trả phòng". */
async function viec(loai, mssv) {
  await menu('Việc cần làm')
  await chon(page.getByRole('combobox', { name: 'Loại việc' }), loai)
  await bam(dong(mssv).getByRole('button').first())
}

async function kiemNhatKy(ketQua) {
  const xong = page.waitForResponse((r) => r.url().endsWith('/audit-log/check') && r.request().method() === 'POST')
  await bam(btn('Kiểm tra toàn vẹn'))
  await xong
  await thay(ketQua)
}

async function moThang(thang) {
  const card = page.locator('.ant-card').filter({ hasText: 'Tháng nhập chỉ số' }).first()
  await ngay(card.locator('input').first(), thang)
  await bam(btn('Mở tháng', card))
  await page.waitForTimeout(500)
}

async function nhapCsv(thang) {
  await chon(page.getByRole('combobox', { name: 'Tháng' }), `Tháng ${thang}`)
  dem.bam += 2
  await page.locator('input[type=file]').first().setInputFiles(join(REPO, `docs/demo/du-lieu-14-canh/chi-so-dien-nuoc-thang-${thang.replace('/', '-')}.csv`))
  await thay('8/8')
  await bam(btn('Đóng', hop('Kết quả tải file CSV')))
}

async function tim(mssv) {
  await go(page.getByPlaceholder('MSSV hoặc họ tên'), mssv)
  await page.keyboard.press('Enter')
  await dong(mssv).waitFor()
}

/** Đường lùi khi điện thoại hỏng: quầy trả phòng hộ, tua 3 ngày cho hệ thống tự quyết toán. Không có khiếu nại. */
async function traPhongTaiQuay() {
  await menu('Quầy KTX')
  await tim('SE200035')
  await bam(btn('Check-out', dong('SE200035')))
  const d = hop('Trả phòng (check-out)')
  await d.locator('tr').filter({ hasText: 'Đèn trần' }).waitFor()
  await bam(d.getByText('Tất cả Tốt').first())
  await bam(d.locator('tr').filter({ hasText: 'Đèn trần' }).getByText('Mất', { exact: true }))
  await chon(d.locator('.leave-reason'), 'Lý do khách quan từ nhà trường')
  await bam(btn('Tính quyết toán', d))
  await d.getByText('Bảng kê dự kiến').waitFor()
  ghi((await d.locator('.ant-descriptions').last().innerText()).replaceAll('\n', ' | '))
  await bamThay(btn('Lập biên bản và gửi bảng kê', d), 'Đã gửi bảng kê')
  await page.getByText('Đã gửi bảng kê').waitFor({ state: 'hidden', timeout: 15_000 }) // thông báo 8 giây che nút Tùy chọn…
  await tua(3, 'quyết toán')
  await menu('Thanh toán')
  await bam(page.getByRole('tab', { name: 'Cần hoàn' }))
  ghi(await dong('SE200035').innerText())
  await bam(btn('Đã hoàn', dong('SE200035')))
  const h = hop('Ghi nhận đã hoàn')
  await go(h.getByLabel('Mã tham chiếu chuyển khoản hoàn'), 'FT27022001')
  await bamThay(btn('Lưu', h), 'Đã ghi nhận hoàn tiền')
}

async function dienThoaiTraPhong(id) {
  const { items: mon, minOverviewPhotos } = await api('B', 'GET', '/me/inspection-items') // app 1.3.0 không gửi bookingId
  ghi(`biên bản trả phòng: ${mon.length} món, ${minOverviewPhotos} ảnh toàn cảnh`)
  const anh = async () => {
    const t = await api('B', 'POST', '/me/capture-tokens', { bookingId: id, recordKind: 'CHECK_OUT' })
    const f = new FormData()
    const bytes = readFileSync(ANH)
    f.set('file', new Blob([bytes], { type: 'image/png' }), 'a.png')
    f.set('token', t.token)
    f.set('sha256', createHash('sha256').update(bytes).digest('hex'))
    return (await api('B', 'POST', '/me/photos', f)).id
  }
  const den = mon.find((m) => m.name === 'Đèn trần')
  await api('B', 'POST', `/me/bookings/${id}/check-out`, {
    items: await Promise.all(mon.map(async (m) => (m === den
      ? { code: m.code, condition: 'MISSING', note: 'Không thấy đèn', photoIds: [await anh()] } : { code: m.code, condition: 'OK' }))),
    overviewPhotoIds: await Promise.all(Array.from({ length: minOverviewPhotos }, anh)),
  })
}

// ---------- chạy ----------

let loi
const bang = []
try {
  if (TU === 1) for (const ten of ['QL', ...Object.keys(SINH_VIEN)]) await moTab(ten) // chạy tiếp thì mở tab khi cần
  for (const [i, [ten, chay]] of Object.entries(CANH).entries()) {
    if (i + 1 < TU || i + 1 > DEN) continue
    dem = { bam: 0, go: 0 }
    tu = Date.now()
    console.log(`Cảnh ${i + 1}: ${ten}`)
    try {
      await chay()
    } finally {
      bang.push({ canh: i + 1, ten, ...dem, giay: Math.round((Date.now() - tu) / 1000) })
    }
  }
} catch (e) {
  loi = e
  console.error(e)
  await page.screenshot({ path: join(OUT, 'loi.png') }).catch(() => {})
}
await browser.close()
console.table(bang)
if (loi) process.exit(1)
