// Chạy thử tự động câu chuyện bốn sinh viên (03/11/2026 → 30/04/2027). Dừng ở chỗ đầu tiên sai kết quả, lưu loi.png.
// Bước làm trên web thì bấm giao diện; bước chỉ có trên app điện thoại thì gọi đúng API mà app gọi.
// Cần dữ liệu demo vừa tạo. Biến môi trường: WEB, MAILPIT, OUT, HEADED, CHANNEL, TU_CANH, DEN_CANH như chay-thu-bao-ve.mjs;
// ADMIN_EMAIL, ADMIN_PASSWORD: tài khoản quản trị; NV_PASSWORD: mật khẩu đặt cho quanly@ nếu chưa có; BO: đường cắt giờ (5bc, 11c);
// A_TAI_QUAY=1: A trả phòng tại quầy trên web thay cho app (phương án chỉ có một điện thoại).
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright'

const REPO = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const WEB = process.env.WEB ?? 'http://localhost:5173'
const MAILPIT = process.env.MAILPIT ?? 'http://localhost:8025'
const ADMIN = [process.env.ADMIN_EMAIL ?? 'manager.tanuyen@fpt.edu.vn', process.env.ADMIN_PASSWORD ?? 'Admin@123']
const NV_PASSWORD = process.env.NV_PASSWORD ?? 'Demo-KTX-2026'
const OUT = resolve(process.env.OUT ?? join(REPO, 'docs/demo/video/4-sinh-vien'))
const TU = Number(process.env.TU_CANH ?? 1) // chạy tiếp từ cảnh này trên dữ liệu của lần chạy trước
const DEN = Number(process.env.DEN_CANH ?? 99)
const BO = process.env.BO // đường cắt giờ của kịch bản: "5bc" bỏ máy xếp phòng, "11c" bỏ khiếu nại
if (BO && !['5bc', '11c'].includes(BO)) throw new Error('BO chỉ nhận 5bc hoặc 11c')
const PHIEN = join(OUT, 'phien.json')
const ANH = join(OUT, 'anh-bien-ban.png')

const SINH_VIEN = {
  A: ['AI200001', 'sv001'], B: ['IA190012', 'sv012'], C: ['IA200017', 'sv017'], D: ['AI190036', 'sv036'],
}
const NHAN_VIEN = { QL: 'quanly@campusstay.test' } // kịch bản dùng một tài khoản quản lý cho mọi việc nhân viên
const TU_GIA = 1_200_000
const REM_GIA = 500_000
const PHI_SUA = 150_000

mkdirSync(OUT, { recursive: true })
writeFileSync(ANH, Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==', 'base64'))
const browser = await chromium.launch({ channel: process.env.CHANNEL, headless: !process.env.HEADED })
const context = await browser.newContext({ viewport: { width: 1366, height: 768 }, locale: 'vi-VN', acceptDownloads: true })
context.setDefaultTimeout(10_000)
const phien = TU > 1 && existsSync(PHIEN) ? JSON.parse(readFileSync(PHIEN, 'utf8')) : {}
const tabs = {}
let page
let tu = Date.now()

// ---------- thao tác ----------

const ghi = (text) => console.log(`    [${Math.round((Date.now() - tu) / 1000)}s] ${text}`)
const tien = (n) => `${Number(n).toLocaleString('vi-VN')} đ`

function dung(dieuKien, moTa) {
  if (!dieuKien) throw new Error(`SAI: ${moTa}`)
  ghi(`đúng: ${moTa}`)
}

const btn = (name, scope = page) =>
  scope.getByRole('button', { name: name instanceof RegExp ? name : new RegExp(`^(loading )?${name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}$`) }).last()
const hop = (name) => page.getByRole('dialog').filter({ hasText: name, visible: true }).last()
const nganKeo = (name) => page.locator('.ant-drawer').filter({ hasText: name })
const dong = (text, scope = page) => scope.locator('tr').filter({ hasText: text, visible: true }).first()
const thay = (text, timeout = 10_000) => page.getByText(text).filter({ visible: true }).first().waitFor({ timeout })

async function bam(loc) {
  await loc.click()
  await page.waitForTimeout(150)
}

async function go(loc, text) {
  await loc.click()
  await loc.fill(text)
}

async function bamThay(loc, text) {
  const xong = thay(text)
  await bam(loc)
  await xong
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

async function anhMan(ten) {
  await page.screenshot({ path: join(OUT, `${ten}.png`) })
}

/** Sang tab của một người; tab được tải lại để thấy việc người khác vừa làm. */
async function tab(ten, duong) {
  if (!tabs[ten]) await moTab(ten)
  page = tabs[ten]
  await page.bringToFront()
  await page.goto(WEB + (duong ?? (SINH_VIEN[ten] ? '/student' : '/')))
  await page.waitForLoadState('networkidle')
}

async function goiThang(method, path, body, bearer) {
  const form = body instanceof FormData
  const r = await fetch(`${WEB}/api/v1${path}`, {
    method, body: form ? body : body && JSON.stringify(body),
    headers: { ...(bearer ? { Authorization: `Bearer ${bearer}` } : {}), ...(form || !body ? {} : { 'Content-Type': 'application/json' }) },
  })
  const text = await r.text()
  return { status: r.status, body: text ? JSON.parse(text) : null }
}

async function goi(ten, method, path, body) {
  if (!phien[ten]) {
    const dang = page
    await moTab(ten)
    page = dang
    await page?.bringToFront()
  }
  return goiThang(method, path, body, phien[ten]['cs.token'])
}

async function api(ten, method, path, body) {
  const r = await goi(ten, method, path, body)
  if (r.status >= 300) throw new Error(`${ten} ${method} ${path}: ${r.status} ${JSON.stringify(r.body)}`)
  return r.body
}

/** Lệnh phải bị từ chối với đúng mã lỗi. */
async function biTuChoi(ten, method, path, body, status, code) {
  const r = await goi(ten, method, path, body)
  dung(r.status === status && r.body?.code === code, `${ten} bị từ chối ${status} ${code} (nhận ${r.status} ${r.body?.code}: ${r.body?.message ?? ''})`)
}

async function thu(email, sau, mau) {
  for (let i = 0; i < 40; i++) {
    const r = await (await fetch(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:"${email}"`)}&limit=5`)).json()
    for (const m of r.messages ?? []) {
      if (new Date(m.Created) < sau) continue
      const khop = (await (await fetch(`${MAILPIT}/api/v1/message/${m.ID}`)).json()).Text.match(mau)
      if (khop) return khop[1]
    }
    await new Promise((ok) => setTimeout(ok, 500))
  }
  throw new Error(`Không thấy thư cho ${email}`)
}

/** Nhân viên trong dữ liệu demo chưa có mật khẩu: quản trị cấp mật khẩu tạm, rồi đổi sang NV_PASSWORD. */
async function datMatKhau(email) {
  const dangNhap = async (e, p) => goiThang('POST', '/auth/login', { email: e, password: p })
  if ((await dangNhap(email, NV_PASSWORD)).status === 200) return
  const admin = await dangNhap(...ADMIN)
  if (admin.status !== 200) throw new Error(`Không đăng nhập được quản trị ${ADMIN[0]}: ${admin.status} ${admin.body?.code}`)
  const bearer = admin.body.accessToken
  const { id } = (await goiThang('GET', '/admin/accounts', null, bearer)).body.find((a) => a.email === email)
  const sau = Date.now() - 2000
  const cap = await goiThang('POST', `/admin/accounts/${id}/reset-password`, null, bearer)
  if (cap.status >= 300) throw new Error(`Cấp mật khẩu cho ${email}: ${cap.status} ${JSON.stringify(cap.body)}`)
  const tam = await thu(email, sau, /Mật khẩu tạm: (\S+)/)
  const lan1 = await dangNhap(email, tam)
  const doi = await goiThang('POST', '/auth/change-password', { currentPassword: tam, newPassword: NV_PASSWORD }, lan1.body?.accessToken)
  if (doi.status !== 200) throw new Error(`Đổi mật khẩu ${email}: ${doi.status} ${JSON.stringify(doi.body)}`)
}

async function moTab(ten) {
  tabs[ten] = page = await context.newPage()
  if (NHAN_VIEN[ten] && !phien[ten]) await datMatKhau(NHAN_VIEN[ten])
  await page.goto(`${WEB}/login`)
  if (phien[ten]) {
    await page.evaluate((s) => Object.entries(s).forEach(([k, v]) => sessionStorage.setItem(k, v)), phien[ten])
    return
  }
  if (NHAN_VIEN[ten]) {
    await page.getByRole('tab', { name: 'Nhân viên' }).click()
    await page.getByLabel('Email').fill(NHAN_VIEN[ten])
    await page.getByLabel('Mật khẩu').fill(NV_PASSWORD)
  } else {
    const [mssv, hopThu] = SINH_VIEN[ten]
    const sau = Date.now() - 2000
    await page.getByRole('tab', { name: 'Sinh viên' }).click()
    await page.getByLabel('MSSV').fill(mssv)
    await btn('Gửi mã').click()
    await page.locator('.ant-otp input').first().click()
    await page.keyboard.type(await thu(`${hopThu}@sv.campusstay.test`, sau, /\b(\d{6})\b/))
  }
  await btn('Đăng nhập').click()
  await page.waitForURL((u) => !u.pathname.startsWith('/login'))
  phien[ten] = await page.evaluate(() => ({ ...sessionStorage }))
  writeFileSync(PHIEN, JSON.stringify(phien))
}

const ngayVn = (iso) => new Date(iso).toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' })
const homNay = async () => ngayVn((await api('QL', 'GET', '/clock')).now)

/** Tua tới ngày (yyyy-mm-dd) bằng thanh "Giờ demo" của quản lý. */
async function tuaToi(ngay) {
  const so = Math.round((new Date(ngay) - new Date(await homNay())) / 86_400_000)
  if (so <= 0) throw new Error(`Giờ demo đã tới ${await homNay()}, không tua tới ${ngay} được`)
  await tab('QL')
  await bam(btn('Tùy chọn…'))
  await go(hop('Tua thời gian').getByLabel('Số ngày'), String(so))
  await bam(btn('Tua', hop('Tua thời gian')))
  const b = hop('Kết quả chạy tác vụ')
  await b.waitFor({ timeout: 180_000 })
  ghi(`tua ${so} ngày: ${(await b.innerText()).replaceAll('\n', ' | ').slice(0, 600)}`)
  await bam(btn('OK', b))
  dung(await homNay() === ngay, `giờ demo là ${ngay}`)
}

// ---------- đọc kết quả ----------

const luotO = (ten) => api(ten, 'GET', '/me/stays')
const dangO = async (ten) => (await luotO(ten)).find((s) => s.status === 'CHECKED_IN' || s.status === 'OVERSTAY')
const oDau = (s) => `${s?.room} ${s?.bedLabel}`
const laGiuong = (s, phong, giuong) => Boolean(s) && String(s.room).includes(phong) && String(s.bedLabel).endsWith(giuong)
const hoaDon = async (ten, kind) => (await api(ten, 'GET', '/me/invoices')).filter((i) => i.kind === kind)

/** Trả hết hóa đơn mới nhất của loại này trên trang Hóa đơn, bằng nút giả lập. */
async function traHoaDon(ten, kind) {
  const [hd] = (await hoaDon(ten, kind)).filter((i) => Number(i.remaining) > 0)
  dung(hd, `${ten} có hóa đơn ${kind} còn ${tien(hd?.remaining)}`)
  await tab(ten, '/student/invoices')
  await bam(page.locator('.ant-card').filter({ hasText: hd.code }).first().getByText('Xem chi tiết và cách trả'))
  await bamThay(btn('Giả lập đã chuyển khoản'), 'Đã giả lập chuyển khoản')
  const sau = (await hoaDon(ten, kind)).find((i) => i.id === hd.id)
  dung(sau.status === 'PAID', `hóa đơn ${hd.code} (${tien(hd.amount)}) đã trả đủ`)
}

async function giaHan(ten, giuong) {
  await tab(ten, '/student/registration')
  await bamThay(btn('Gia hạn'), 'Nội dung chuyển khoản')
  await bamThay(btn('Giả lập đã chuyển khoản'), 'Đã giả lập chuyển khoản')
  await thay(`Bạn giữ giường ${giuong}`)
  await anhMan(`gia-han-${ten}`)
  ghi(`đúng: ${ten} gia hạn, giữ giường ${giuong}`)
}

/** Ảnh và các món như app gửi. {@code hong}: mã món → ghi chú. */
async function bienBan(ten, bookingId, kind, hong = {}) {
  const { items, minOverviewPhotos } = await api(ten, 'GET', `/me/inspection-items?bookingId=${bookingId}`)
  const anh = async () => {
    const t = await api(ten, 'POST', '/me/capture-tokens', { bookingId, recordKind: kind })
    const f = new FormData()
    const bytes = readFileSync(ANH)
    f.set('file', new Blob([bytes], { type: 'image/png' }), 'a.png')
    f.set('token', t.token)
    f.set('sha256', createHash('sha256').update(bytes).digest('hex'))
    return (await api(ten, 'POST', '/me/photos', f)).id
  }
  const mon = []
  for (const m of items) {
    mon.push(hong[m.code] ? { code: m.code, condition: 'DAMAGED', note: hong[m.code], photoIds: [await anh()] } : { code: m.code, condition: 'OK' })
  }
  const overviewPhotoIds = []
  for (let i = 0; i < minOverviewPhotos; i++) overviewPhotoIds.push(await anh())
  return { items: mon, overviewPhotoIds }
}

const tinhTrang = (items, code) => items.find((i) => i.code === code)?.condition

/** Mở việc trong "Việc cần làm" của tab đang đứng. */
async function viec(loai, mssv) {
  await menu('Việc cần làm')
  await chon(page.getByRole('combobox', { name: 'Loại việc' }), loai)
  await bam(dong(mssv).getByRole('button').first())
}

/** Nhân viên xem biên bản trả phòng của sinh viên và gửi bảng kê. */
async function kiemTraPhong(mssv, { lyDo, phi, lyDoPhi } = {}) {
  await tab('QL')
  await viec('Kiểm tra phòng và đổi mã cửa', mssv)
  const d = nganKeo('Kiểm tra trả phòng')
  await btn('Tính bảng kê', d).waitFor()
  if (lyDo) await chon(d.locator('.leave-reason'), lyDo)
  if (phi) {
    await go(d.locator('.ant-input-number-input').first(), String(phi))
    await go(d.getByPlaceholder('Lý do (bắt buộc khi sửa số tiền)'), lyDoPhi)
  }
  await bam(btn('Tính bảng kê', d))
  await d.getByText('Bảng kê dự kiến').waitFor()
  ghi((await d.locator('.ant-descriptions').last().innerText()).replaceAll('\n', ' | '))
  await anhMan(`bang-ke-${mssv}`)
  await bamThay(btn('Xác nhận kiểm tra', d), 'Đã gửi bảng kê')
}

/** A ra quầy trả phòng: nhân viên lập biên bản trên web, không cần điện thoại của A. */
async function traTaiQuay() {
  await tab('QL')
  await menu('Quầy KTX')
  await go(page.getByPlaceholder('MSSV hoặc họ tên'), 'AI200001')
  await page.keyboard.press('Enter')
  await bam(btn('Check-out', dong('AI200001')))
  const h = hop('Trả phòng (check-out)')
  await dong('Rèm', h).waitFor()
  await bam(h.getByText('Tất cả Tốt').first())
  await bam(dong('Rèm', h).getByText('Hỏng', { exact: true }))
  await h.locator('.ant-upload-picture-card-wrapper input[type=file]').setInputFiles(ANH)
  await page.waitForTimeout(800) // ảnh đang tải lên
  await chon(h.locator('.leave-reason'), 'Tự xin rời, bảo lưu, thôi học')
  await bam(btn('Tính quyết toán', h))
  await h.getByText('Bảng kê dự kiến').waitFor()
  ghi((await h.locator('.ant-descriptions').last().innerText()).replaceAll('\n', ' | '))
  await anhMan('tra-phong-quay-A')
  await bamThay(btn('Lập biên bản và gửi bảng kê', h), 'Đã gửi bảng kê')
}

// ---------- các cảnh ----------

const CANH = {
  async '03/11 C chuyển phòng, có kiểm phòng cũ'() {
    dung(await homNay() === '2026-11-03', 'dữ liệu mới, giờ demo 03/11/2026')
    await tab('QL')
    await menu('Tổng quan')
    await chon(page.getByRole('combobox', { name: 'Kỳ', exact: true }), 'Fall2026')
    const lapDay = page.locator('.ant-card').filter({ hasText: 'Tỷ lệ lấp đầy' }).first()
    await lapDay.getByText('120 đang ở').waitFor()
    const so = (await lapDay.innerText()).replaceAll('\n', ' | ')
    await anhMan('tong-quan')
    dung(/\b60([.,]0)?\s?%/.test(so), `Tổng quan Fall2026: ${so}`)
    const cu = await dangO('C')
    dung(laGiuong(cu, 'DOM_A-103', ''), `C đang ở ${oDau(cu)}`)
    await tab('C', '/student/room')
    await bam(btn('Xin đổi phòng'))
    let d = hop('Xin đổi phòng')
    await chon(d.getByRole('combobox', { name: 'Loại phòng mong muốn' }), 'Phòng 4 người có điều hòa')
    await go(d.getByLabel('Lý do', { exact: true }), 'Em muốn ở phòng ít người hơn')
    await bamThay(btn('Gửi đơn', d), 'Đã gửi đơn')

    await tab('QL')
    await menu('Đổi phòng')
    await bam(dong('IA200017').getByRole('button').first())
    const [don] = await api('C', 'GET', '/me/room-changes')
    await biTuChoi('QL', 'POST', `/admin/room-changes/${don.request.id}/approve`, { bedSpaceId: 1 }, 422, 'OLD_ROOM_RECORD_REQUIRED')
    await bam(btn('Duyệt'))
    d = hop('Duyệt chuyển phòng')
    await dong('Tủ', d).waitFor()
    await bam(d.getByText('Tất cả Tốt').first())
    await go(d.getByRole('combobox', { name: 'Giường mới' }), 'A-101 / B3')
    await bam(page.locator('.ant-select-dropdown:visible .ant-select-item-option').filter({ hasText: 'DOM_A-101 / B3' }).first())
    await anhMan('duyet-chuyen-phong')
    await bamThay(btn('Duyệt và chuyển', d), 'Đã duyệt đơn và đổi giường')

    const moi = await dangO('C')
    dung(laGiuong(moi, 'DOM_A-101', 'B3'), `C sang ${oDau(moi)}`)
    dung((await luotO('C')).find((s) => s.bookingId === cu.bookingId).status === 'TRANSFERRED', 'lượt ở cũ đã đóng')
    const bb = await api('QL', 'GET', `/admin/bookings/${cu.bookingId}/inspections`)
    dung(bb.some((r) => r.kind === 'CHECK_OUT'), 'phòng cũ có biên bản trả')
    dung((await hoaDon('C', 'DAMAGE')).length === 0, 'phòng cũ không hỏng gì, không có hóa đơn bồi thường')
    await traHoaDon('C', 'ROOM_DIFF')
  },

  async '03/11 A và C gia hạn, B bị chặn'() {
    await giaHan('C', 'DOM_A-101 / B3')
    await giaHan('A', 'DOM_A-101 / B2')
    await tab('QL')
    await menu('Sinh viên')
    await go(page.getByPlaceholder('MSSV, họ tên, email'), 'IA190012')
    await page.keyboard.press('Enter')
    await bam(page.getByRole('link', { name: 'IA190012' }))
    const diem = page.locator('.ant-card').filter({ hasText: 'Điểm uy tín' }).last()
    await diem.getByText('45 / 100').waitFor()
    const viPham = await diem.locator('tbody tr.ant-table-row').allInnerTexts()
    await diem.scrollIntoViewIfNeeded()
    await anhMan('vi-pham-B')
    dung(viPham.length === 2, `B còn 45 / 100 điểm, vi phạm: ${viPham.map((v) => v.replace(/\s+/g, ' ')).join(' || ')}`)
    await tab('B', '/student/registration')
    await thay('dưới mức tối thiểu 50')
    await anhMan('chan-gia-han-B')
    await biTuChoi('B', 'POST', '/me/applications', { type: 'RENEWAL' }, 422, 'CREDIT_TOO_LOW')
  },

  async '06/11 D khảo sát, đăng ký, được xếp tay'() {
    await tuaToi('2026-11-06')
    await tab('D', '/student/survey')
    const cau = page.locator('.ant-radio-group')
    await cau.first().waitFor()
    const so = await cau.count()
    for (let i = 0; i < so; i++) await bam(cau.nth(i).locator('label').nth(2))
    await bamThay(btn('Lưu câu trả lời'), 'Đã lưu câu trả lời')
    ghi(`${so} câu khảo sát`)
    await tab('D', '/student/registration')
    await bam(btn('Giữ chỗ', page.locator('.ant-card').filter({ hasText: 'Phòng 4 người có điều hòa' }).last()))
    await bamThay(btn('Giữ chỗ', hop('Giữ chỗ')), 'Nội dung chuyển khoản')
    await bamThay(btn('Giả lập đã chuyển khoản'), 'Đã giả lập chuyển khoản')
    await thay(/chờ xếp phòng/i)
    const [don] = (await api('D', 'GET', '/me/applications')).filter((a) => a.status === 'PAID_WAITING_ALLOCATION')
    dung(don, 'đơn của D đã trả tiền, chờ xếp')

    await tab('QL')
    await menu('Kỳ học')
    await bam(page.getByRole('link', { name: 'Spring2027' }).or(page.getByText('Spring2027', { exact: true })).first())
    await bam(page.getByRole('tab', { name: 'Đơn đăng ký' }))
    await go(page.getByPlaceholder('MSSV, họ tên'), 'AI190036')
    await page.keyboard.press('Enter')
    await bam(btn('Xếp tay', dong('AI190036')))
    const d = hop('Xếp tay')
    await go(d.getByRole('combobox'), 'DOM_B-102')
    await bam(page.locator('.ant-select-dropdown:visible .ant-select-item-option').filter({ hasText: 'DOM_B-102 / B2' }).first())
    await anhMan('xep-tay-D')
    await bamThay(btn('Xếp vào giường này', d), /Đã xếp /)
    const s = (await luotO('D')).find((x) => x.status === 'ASSIGNED')
    dung(laGiuong(s, 'DOM_B-102', 'B2'), `D được xếp ${oDau(s)}`)

    if (BO === '5bc') return ghi('bỏ 5b, 5c: không cho máy xếp phòng')
    await bam(page.getByRole('tab', { name: 'Xếp phòng' }))
    await bam(btn('Xem trước'))
    await thay(/· 7 ngoại lệ/)
    await anhMan('xep-phong-ngoai-le')
    await bam(page.getByRole('switch'))
    await bam(btn('Xem trước'))
    await thay(/40 sẽ xếp · 0 ngoại lệ/)
    await bam(btn('Xác nhận xếp phòng'))
    await bam(btn('Xác nhận', hop('Xác nhận xếp phòng?')))
    await btn('Xác nhận xếp phòng').waitFor({ state: 'hidden', timeout: 30_000 })
    const [ban] = await api('QL', 'GET', `/admin/terms/${s.termId}/allocation-batches`)
    dung(ban.status === 'COMMITTED' && ban.bookingCount === 40, `máy xếp ${ban.bookingCount} sinh viên còn lại`)
  },

  async '04/01 B quá hạn, quầy trả phòng hộ, phát hành điện nước'() {
    await tuaToi('2027-01-04')
    const b = await dangO('B')
    dung(b?.status === 'OVERSTAY', `B ở ${oDau(b)}, trạng thái ${b?.status}`)
    const d = (await luotO('D')).find((x) => x.status === 'ASSIGNED')
    await biTuChoi('D', 'POST', `/me/bookings/${d.bookingId}/check-in`, null, 409, 'BED_STILL_OCCUPIED')

    await tab('QL')
    await menu('Quầy KTX')
    await go(page.getByPlaceholder('MSSV hoặc họ tên'), 'IA190012')
    await page.keyboard.press('Enter')
    await bam(btn('Check-out', dong('IA190012')))
    const h = hop('Trả phòng (check-out)')
    await dong('Tủ', h).waitFor()
    await bam(h.getByText('Tất cả Tốt').first()) // Bàn học thật ra hỏng: nhân viên bỏ sót
    await bam(dong('Tủ', h).getByText('Hỏng', { exact: true }))
    await h.locator('.ant-upload-picture-card-wrapper input[type=file]').setInputFiles(ANH)
    await go(h.getByPlaceholder(/Lý do trả phòng hộ/), 'Quá hạn 3 ngày, đã gọi hai lần, sinh viên đã dọn đồ đi')
    await page.waitForTimeout(800) // ảnh đang tải lên
    await bam(btn('Tính quyết toán', h))
    await h.getByText('Bảng kê dự kiến').waitFor()
    ghi((await h.locator('.ant-descriptions').last().innerText()).replaceAll('\n', ' | '))
    await anhMan('tra-phong-ho-B')
    await bamThay(btn('Lập biên bản và gửi bảng kê', h), 'Đã gửi bảng kê')
    const s = await api('B', 'GET', `/me/bookings/${b.bookingId}/settlement`)
    dung(s.bookingStatus === 'CHECKOUT_REVIEW' && Number(s.statement.damageAmount) === TU_GIA,
      `bảng kê của B: hư hỏng ${tien(s.statement.damageAmount)}, quá hạn ${s.statement.overstayDays} ngày ${tien(s.statement.overstayAmount)}`)
    // B chưa đồng ý bảng kê thì vẫn giữ giường.
    await biTuChoi('D', 'POST', `/me/bookings/${d.bookingId}/check-in`, null, 409, 'BED_STILL_OCCUPIED')

    await tab('QL')
    await menu('Chốt điện nước')
    await bam(page.getByRole('tab', { name: 'Điện nước theo kỳ' }))
    const card = page.locator('.ant-card').filter({ hasText: 'Điện nước theo kỳ' }).first()
    await chon(card.getByRole('combobox', { name: 'Kỳ' }), 'Fall2026')
    await bam(btn('Mở đợt tính', card))
    await bam(btn('Xem trước'))
    await thay('Tổng tiền điện nước', 30_000)
    await anhMan('dien-nuoc')
    await bam(btn('Phát hành'))
    const xong = thay(/Đã phát hành \d+ hóa đơn/, 60_000)
    await bam(page.locator('.ant-popconfirm:visible').getByRole('button').last())
    await xong
    const dot = (await api('QL', 'GET', '/admin/utility-runs')).find((r) => r.termName === 'Fall2026')
    dung(dot.status === 'ISSUED' && dot.invoiceCount > 0, `đợt điện nước Fall2026: ${dot.invoiceCount} hóa đơn, ${tien(dot.totalAmount)}`)
  },

  async '07/01 B tự quyết toán, D nhận phòng'() {
    await tuaToi('2027-01-07')
    const b = (await luotO('B')).find((x) => x.termName === 'Fall2026')
    const s = await api('B', 'GET', `/me/bookings/${b.bookingId}/settlement`)
    dung(b.status === 'CHECKED_OUT' && s.finalSettlement, 'sau 72 giờ B được tự quyết toán')
    const [hong] = await hoaDon('B', 'DAMAGE')
    const [quaHan] = await hoaDon('B', 'OVERSTAY')
    dung(Number(hong?.amount) === TU_GIA, `hóa đơn bồi thường của B ${tien(hong?.amount)}`)
    dung(Number(quaHan?.amount) > 0, `hóa đơn ở quá hạn của B ${tien(quaHan?.amount)}`)
    dung((await hoaDon('B', 'UTILITY')).length === 1, 'B có hóa đơn điện nước Fall2026')

    const d = (await luotO('D')).find((x) => x.status === 'ASSIGNED')
    await api('D', 'POST', `/me/bookings/${d.bookingId}/check-in`)
    const bb = await api('D', 'POST', `/me/bookings/${d.bookingId}/inspections`, { kind: 'CHECK_IN', ...await bienBan('D', d.bookingId, 'CHECK_IN') })
    dung(tinhTrang(bb.items, 'WARDROBE') === 'DAMAGED', 'D khai Tủ Tốt, biên bản ghi hỏng từ trước')
    dung(tinhTrang(bb.items, 'DESK') === 'OK', 'Bàn học là Tốt (nhân viên bỏ sót)')
  },

  async '01/03 D báo Bàn học hỏng, nhân viên sửa'() {
    await tuaToi('2027-03-01')
    const ban = (await api('D', 'GET', '/me/assets')).find((a) => a.code.includes('DESK') || a.name === 'Bàn học')
    dung(ban?.condition === 'OK', `sổ ghi ${ban?.name} (${ban?.code}) là Tốt trước khi báo`)
    const phieu = (await api('D', 'POST', '/me/maintenance-requests', {
      category: ban.requestCategory, description: 'Mặt bàn học bị nứt, chân bàn lung lay', urgency: 'NORMAL', staffMayEnter: true, photoIds: [], assetId: ban.id,
    })).request
    await tab('QL') // 8 giờ sáng tòa B chưa có ca trực (ca từ 14:00) nên phiếu chưa giao cho ai, quản lý nhận
    await menu('Sửa chữa')
    await bam(page.getByRole('button', { name: phieu.code, exact: true }))
    await bamThay(btn('Nhận việc'), 'Bạn đã nhận phiếu')
    await bamThay(btn('Xác nhận hỏng'), 'Đã ghi món bị hỏng vào sổ tài sản')
    dung((await api('D', 'GET', '/me/assets')).find((a) => a.id === ban.id).condition === 'DAMAGED', 'sổ tài sản ghi Bàn học hỏng')
    await anhMan('xac-nhan-hong')
    await bam(btn('Đã sửa xong'))
    await go(page.getByLabel('Kết quả sửa chữa'), 'Đã thay mặt bàn và siết chân bàn')
    await bamThay(btn('Lưu', hop('Kết quả sửa chữa').or(hop('Đã sửa xong')).last()), 'Đã báo sinh viên xác nhận')
    await api('D', 'POST', `/me/maintenance-requests/${phieu.id}/confirm`)
    dung((await api('D', 'GET', '/me/assets')).find((a) => a.id === ban.id).condition === 'OK', 'sửa xong, sổ ghi Bàn học Tốt')
  },

  async '01/03 A trả phòng, C khiếu nại, quản lý quyết định'() {
    const a = await dangO('A')
    const c = await dangO('C')
    if (process.env.A_TAI_QUAY) await traTaiQuay()
    else {
      await api('A', 'POST', `/me/bookings/${a.bookingId}/check-out`, await bienBan('A', a.bookingId, 'CHECK_OUT', { CURTAIN: 'Rèm rách một mảng' }))
      await kiemTraPhong('AI200001', { lyDo: 'Tự xin rời, bảo lưu, thôi học' })
    }
    const s = await api('A', 'GET', `/me/bookings/${a.bookingId}/settlement`)
    dung(Number(s.statement.roomRefundAmount) === 0, 'A tự xin rời: hoàn tiền phòng 0 đ')
    const [rem] = await api('QL', 'GET', `/admin/bookings/${a.bookingId}/damage-charges`)
    const phan = rem.shares.map((x) => Number(x.amount))
    dung(rem.itemCode === 'CURTAIN' && phan.length === 3 && phan.reduce((x, y) => x + y, 0) === REM_GIA,
      `Rèm ${tien(rem.total)} chia ${rem.shares.map((x) => `${x.studentCode} ${tien(x.amount)}`).join(', ')}`)
    const cuaC = rem.shares.find((x) => x.studentCode === 'IA200017')
    dung(cuaC, 'C có phần trong tiền Rèm')

    if (BO === '11c') return ghi('bỏ 11c: C không khiếu nại, bảng kê của A tự chốt ở lần tua 60')
    await api('C', 'POST', `/me/bookings/${c.bookingId}/settlement/dispute`, { reason: 'Rèm rách do bạn A kéo mạnh, em không dùng rèm đó' })
    await tab('QL')
    await viec('Khiếu nại bảng kê', 'AI200001')
    const d = nganKeo('Bồi thường và khiếu nại')
    await bam(d.getByText('Giữ', { exact: true }).first())
    await go(d.getByPlaceholder('Lý do (bắt buộc)').first(), 'Rèm là đồ dùng chung, không xác định được người làm rách')
    await anhMan('khieu-nai-C')
    await bam(btn('Quyết định và quyết toán', d))
    await bamThay(btn('Quyết định'), 'Đã quyết định khiếu nại và quyết toán')
    dung((await luotO('A')).find((x) => x.bookingId === a.bookingId).status === 'CHECKED_OUT', 'A đã được quyết toán')
    const [hd] = await hoaDon('C', 'DAMAGE')
    dung(Number(hd?.amount) === Number(cuaC.amount), `C nhận hóa đơn Rèm ${tien(hd?.amount)}`)
  },

  async '30/04 D trả phòng, tính phí sửa Bàn học, tất toán'() {
    await tuaToi('2027-04-30')
    if (BO === '11c') {
      dung((await luotO('A')).find((x) => x.termName === 'Spring2027').status === 'CHECKED_OUT', 'A được tự quyết toán khi tua 60')
      const [hd] = await hoaDon('C', 'DAMAGE')
      dung(Number(hd?.amount) === 167_000, `C vẫn nhận hóa đơn Rèm ${tien(hd?.amount)}`)
    }
    const d = await dangO('D')
    await api('D', 'POST', `/me/bookings/${d.bookingId}/check-out`, await bienBan('D', d.bookingId, 'CHECK_OUT', { WARDROBE: 'Tủ hỏng từ trước khi em vào ở' }))
    await kiemTraPhong('AI190036', { phi: PHI_SUA, lyDoPhi: 'Phí sửa bàn học ngày 01/03/2027' })
    const s = await api('D', 'GET', `/me/bookings/${d.bookingId}/settlement`)
    dung(Number(s.statement.defaultDamage) === 0 && Number(s.statement.damageAmount) === PHI_SUA,
      `hệ thống tính 0 đ (Tủ hỏng từ trước), nhân viên nhập ${tien(s.statement.damageAmount)}`)
    await api('D', 'POST', `/me/bookings/${d.bookingId}/settlement/accept`, { reviewedAt: s.reviewedAt })
    dung((await luotO('D')).find((x) => x.bookingId === d.bookingId).status === 'CHECKED_OUT', 'D đã trả phòng xong')
    await traHoaDon('D', 'DAMAGE')
  },
}

// ---------- chạy ----------

let loi
const bang = []
for (const [i, [ten, chay]] of Object.entries(CANH).entries()) {
  if (i + 1 < TU || i + 1 > DEN) continue
  tu = Date.now()
  console.log(`Cảnh ${i + 1}: ${ten}`)
  try {
    await chay()
  } catch (e) {
    loi = e
    console.error(e)
    await page?.screenshot({ path: join(OUT, 'loi.png') }).catch(() => {})
  }
  bang.push({ canh: i + 1, ten, ketQua: loi ? 'HỎNG' : 'đạt', giay: Math.round((Date.now() - tu) / 1000) })
  if (loi) break
}
await browser.close()
console.table(bang)
if (loi) process.exit(1)
