// Kịch bản 2: ngày nhận phòng (lát 19, đặc tả §3). Mỗi VU là một sinh viên, gọi đúng các yêu cầu app gửi.
// Chạy qua loadtest/run-checkin.sh. Biến: BASE_URL, DATA (JSON {staff, tokens, stays:[{booking, room}]}), VUS,
// OFFSET (bỏ qua bao nhiêu sinh viên đã dùng ở bậc trước), SPREAD_S (mọi VU bắt đầu trong bao nhiêu giây, mặc định
// 180), PHOTO_KB (mặc định 500), OUT (file tóm tắt JSON).
import http from 'k6/http';
import { sleep } from 'k6';
import { SharedArray } from 'k6/data';
import { randomBytes, sha256 } from 'k6/crypto';
import { Rate, Trend } from 'k6/metrics';

const API = `${__ENV.BASE_URL || 'https://campusstay.bid'}/api/v1`;
const VUS = Number(__ENV.VUS || 10);
const OFFSET = Number(__ENV.OFFSET || 0);
const SPREAD_S = Number(__ENV.SPREAD_S || 180);
const PHOTO_KB = Number(__ENV.PHOTO_KB || 500);
const students = new SharedArray('students', () => {
  const d = JSON.parse(open(__ENV.DATA));
  return d.stays.map((s, i) => ({ ...s, token: d.tokens[i] })).slice(OFFSET, OFFSET + VUS);
});
// Phòng có người của bậc trước: đã có mã cửa. Đặt lại mã thì backend gửi email cho người đang ở.
const usedRooms = new SharedArray('usedRooms', () => JSON.parse(open(__ENV.DATA)).stays.slice(0, OFFSET).map((s) => s.room));
const staff = new SharedArray('staff', () => [JSON.parse(open(__ENV.DATA)).staff]);

// Những gì app tải lại khi mở và sau mỗi lần ghi (StudentStore.refreshAll).
const REFRESH = ['/me/registration', '/me/invoices', '/me/room', '/me/stays', '/me/notifications', '/me/refund-account',
  '/me/refunds', '/me/survey', '/me/credit', '/me/profile', '/clock'];
const STEPS = ['refresh', 'checkin', 'doorcode', 'token', 'photo', 'submit'];

const done = new Rate('flow_done');
const flow = new Trend('flow_duration', true);

export const options = {
  scenarios: { day: { executor: 'per-vu-iterations', vus: VUS, iterations: 1, maxDuration: '10m' } },
  thresholds: {
    http_req_failed: ['rate==0'],
    flow_done: ['rate==1'],
    // Chỉ để k6 tách số đo theo bước (luôn đạt).
    ...Object.fromEntries(STEPS.flatMap((s) => [[`http_req_duration{step:${s}}`, ['max>=0']],
      [`http_req_waiting{step:${s}}`, ['max>=0']]])),
  },
  summaryTrendStats: ['min', 'med', 'p(95)', 'p(99)', 'max'],
};

const headers = (token) => ({ Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' });

// Nhân viên đặt mã cửa trước ngày nhận phòng.
export function setup() {
  if (students.length < VUS) throw new Error(`Chỉ có ${students.length} sinh viên cho ${VUS} VU`);
  const used = new Set(usedRooms);
  for (const room of new Set(students.map((s) => s.room).filter((r) => !used.has(r)))) {
    const code = String(100000 + Math.floor(Math.random() * 900000));
    const r = http.put(`${API}/admin/rooms/${room}/door-code`, JSON.stringify({ code }), { headers: headers(staff[0]) });
    if (r.status !== 204) throw new Error(`Đặt mã cửa phòng ${room}: ${r.status}`);
  }
}

export default function () {
  const me = students[__VU - 1];
  sleep(Math.random() * SPREAD_S);
  const start = Date.now();
  let ok = false;
  try {
    ok = journey(me);
  } catch (e) { // lỗi script không làm k6 trượt ngưỡng nào, nên phải tự ghi nhận
    console.error(String(e));
  }
  done.add(ok);
  if (ok) flow.add(Date.now() - start);
}

function journey(me) {
  const h = headers(me.token);
  const post = (step, path, body) => check(step, 'POST',
    http.post(API + path, body === undefined ? null : JSON.stringify(body), { headers: h, tags: { step } }));
  const get = (step, path) => check(step, 'GET', http.get(API + path, { headers: h, tags: { step } }));
  const refresh = () => http.batch(REFRESH.map((p) => ['GET', API + p, null, { headers: h, tags: { step: 'refresh' } }]))
    .every((r) => check('refresh', 'GET', r) !== null);

  if (!refresh() || !post('checkin', `/me/bookings/${me.booking}/check-in`) || !refresh()) return false;
  const door = get('doorcode', '/me/door-code');
  if (!door || !/^\d{6}$/.test(door.json('code'))) return false;
  const catalog = get('refresh', '/me/inspection-items');
  if (!catalog) return false;

  const photos = [];
  for (let i = 0; i < 2; i++) {
    const t = post('token', '/me/capture-tokens', { bookingId: me.booking, recordKind: 'CHECK_IN' });
    if (!t) return false;
    // Backend chỉ nhận dạng ảnh bằng 3 byte đầu; phần còn lại ngẫu nhiên nên không nén được, như JPEG thật.
    const bytes = new Uint8Array(randomBytes(PHOTO_KB * 1024));
    bytes.set([0xff, 0xd8, 0xff]);
    const up = check('photo', 'POST', http.post(`${API}/me/photos`, {
      file: http.file(bytes.buffer, 'photo.jpg', 'image/jpeg'), token: t.json('token'), sha256: sha256(bytes.buffer, 'hex'),
    }, { headers: { Authorization: h.Authorization }, tags: { step: 'photo' }, timeout: '120s' }));
    if (!up) return false;
    photos.push(up.json('id'));
  }
  const record = post('submit', `/me/bookings/${me.booking}/inspections`, {
    kind: 'CHECK_IN', overviewPhotoIds: photos,
    items: catalog.json('items').map((c) => ({ code: c.code, condition: 'OK', note: null, photoIds: [] })),
  });
  return record !== null && refresh();
}

// Phản hồi nếu là 2xx, null nếu không. Không in nội dung của bước xem mã cửa.
function check(step, method, res) {
  if (res.status >= 200 && res.status < 300) return res;
  console.warn(`${step} ${method} ${res.status}: ${String(res.error || res.body).slice(0, 200)}`);
  return null;
}

export function handleSummary(data) {
  const m = data.metrics;
  const v = (name, key) => (m[name] ? m[name].values[key] : undefined);
  const ms = (x) => (x === undefined ? '-' : `${Math.round(x)} ms`);
  const trend = (name) => `p50 ${ms(v(name, 'med'))}  p95 ${ms(v(name, 'p(95)'))}  p99 ${ms(v(name, 'p(99)'))}  max ${ms(v(name, 'max'))}`;
  const lines = [`\nVU: ${VUS}   yêu cầu: ${v('http_reqs', 'count')}   yêu cầu/giây: ${v('http_reqs', 'rate').toFixed(1)}`,
    `nhận phòng xong: ${v('flow_done', 'passes')}/${VUS}   lỗi: ${(v('http_req_failed', 'rate') * 100).toFixed(2)}%`,
    `cả hành trình  ${trend('flow_duration')}`,
    ...STEPS.map((s) => `${s.padEnd(9)} ${trend(`http_req_duration{step:${s}}`)}`),
    `photo, không tính thời gian gửi  ${trend('http_req_waiting{step:photo}')}`];
  const bad = Object.entries(m).filter(([, x]) => x.thresholds && Object.values(x.thresholds).some((t) => !t.ok));
  lines.push(bad.length ? `NGƯỠNG KHÔNG ĐẠT: ${bad.map(([k]) => k).join(', ')}` : 'Mọi ngưỡng đạt.');
  const out = { stdout: `${lines.join('\n')}\n` };
  if (__ENV.OUT) out[__ENV.OUT] = JSON.stringify(data, null, 2);
  return out;
}
