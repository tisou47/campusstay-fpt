// Kiểm tràn ngang (lát 28, đặc tả mục 5). Dán vào console của web nhân viên khi đã đăng nhập, rồi gọi:
//   await kiemTranNgang(['/', '/students', ...])
// Mỗi route được mở trong một iframe cùng nguồn, rộng 1366px rồi 375px. Kết quả:
//   1366px: bảng nào cuộn ngang (`.ant-table-content`, `.ant-table-body` có scrollWidth > clientWidth),
//           trừ phần tử nằm trong [data-allow-scroll-x] (sơ đồ tầng).
//   375px:  trang có cuộn ngang không (documentElement.scrollWidth > 376).
// Lát 29 dùng lại được cho web sinh viên.
window.kiemTranNgang = async function kiemTranNgang(routes, { settleMs = 2500 } = {}) {
  const results = []
  for (const route of routes) {
    for (const width of [1366, 375]) {
      const frame = document.createElement('iframe')
      frame.style.cssText = `position:fixed;left:-20000px;top:0;width:${width}px;height:900px;border:0`
      frame.src = route
      document.body.appendChild(frame)
      await new Promise((ok) => frame.addEventListener('load', ok, { once: true }))
      const doc = frame.contentDocument
      // A background browser pane may never advance CSS transitions, leaving the folded sider mid-way at 220px.
      // Real browsers finish in 0.2 s; measure the end state.
      const still = doc.createElement('style')
      still.textContent = '*,*::before,*::after{transition:none!important;animation:none!important}'
      doc.head.appendChild(still)
      // Wait for the data: no skeleton and no spinning table for a moment.
      const until = Date.now() + 15000
      while (Date.now() < until && doc.querySelector('.ant-skeleton, .ant-spin-spinning')) await new Promise((ok) => setTimeout(ok, 200))
      await new Promise((ok) => setTimeout(ok, settleMs))
      const tables = Array.from(doc.querySelectorAll('.ant-table-content, .ant-table-body'))
        .filter((el) => !el.closest('[data-allow-scroll-x]') && el.offsetParent !== null)
        .filter((el) => el.scrollWidth > el.clientWidth + 1)
        .map((el) => (el.closest('.ant-card')?.querySelector('.ant-card-head-title')?.textContent ?? el.querySelector('th')?.textContent ?? '?'))
      const pageOverflow = doc.documentElement.scrollWidth > width + 1
      results.push({ route, width, tablesScrolling: width === 1366 ? tables.join(' | ') : '', pageOverflow, ok: width === 1366 ? tables.length === 0 : !pageOverflow })
      frame.remove()
    }
  }
  console.table(results)
  return results
}
