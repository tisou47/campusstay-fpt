// Kịch bản 1 — mở đăng ký (lát 12, đặc tả §3). Mỗi VU là một sinh viên ảo, dùng token thứ __VU.
// Chạy qua loadtest/run.sh; chạy tay:
//   k6 run -e VUS=100 -e TERM_ID=.. -e ROOM_TYPE_ID=.. -e WEBHOOK_KEY=.. loadtest/registration.js
// Biến: BASE_URL (mặc định https://campusstay.bid), TOKENS (mặc định loadtest/out/tokens.json, đường dẫn
// tương đối tính từ thư mục chứa script này), SPREAD_S (mọi VU bấm trong vòng bao nhiêu giây, mặc định 10),
// PAY_RATIO (tỉ lệ sinh viên giữ được suất sẽ trả tiền, mặc định 0.5), OUT (file tóm tắt JSON).
import http from 'k6/http';
import { sleep } from 'k6';
import { SharedArray } from 'k6/data';
import { Counter, Rate } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'https://campusstay.bid';
const VUS = Number(__ENV.VUS || 10);
const SPREAD_S = Number(__ENV.SPREAD_S || 10);
const PAY_RATIO = Number(__ENV.PAY_RATIO ?? 0.5);
const TERM_ID = Number(__ENV.TERM_ID);
const ROOM_TYPE_ID = Number(__ENV.ROOM_TYPE_ID);
const tokens = new SharedArray('tokens', () => JSON.parse(open(__ENV.TOKENS || 'out/tokens.json')));

// 4xx là câu trả lời nghiệp vụ (409 hết suất); http_req_failed chỉ còn đếm 5xx và lỗi mạng.
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 499 }));

const createValid = new Rate('create_valid');
const readValid = new Rate('read_valid');
const payValid = new Rate('pay_valid');
const create201 = new Counter('create_201');
const createQuota = new Counter('create_409_quota');
const createOther = new Counter('create_other');
const payOk = new Counter('pay_ok');

export const options = {
  scenarios: {
    open: { executor: 'per-vu-iterations', vus: VUS, iterations: 1, maxDuration: '5m' },
  },
  thresholds: {
    http_req_failed: ['rate==0'],
    create_valid: ['rate==1'],
    read_valid: ['rate==1'],
    pay_valid: ['rate==1'],
    // Chỉ để k6 tách số đo theo bước trong tóm tắt (luôn đạt).
    'http_req_duration{step:view}': ['max>=0'],
    'http_req_duration{step:create}': ['max>=0'],
    'http_req_duration{step:mine}': ['max>=0'],
    'http_req_duration{step:pay}': ['max>=0'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  if (!TERM_ID || !ROOM_TYPE_ID) throw new Error('Thiếu TERM_ID hoặc ROOM_TYPE_ID');
  if (tokens.length < VUS) throw new Error(`Chỉ có ${tokens.length} token cho ${VUS} VU`);
  // "Giờ mở" chung: đủ để mọi VU xem trang đăng ký xong.
  return { openAt: Date.now() + 15000 };
}

// Mã lỗi nghiệp vụ; undefined khi thân phản hồi không phải JSON (ví dụ trang lỗi của Cloudflare).
function errorCode(res) {
  try {
    return res.json('code');
  } catch {
    return undefined;
  }
}

// GET của bước xem trang và xem đơn: phải là 200.
function read(path, headers, step) {
  const res = http.get(`${BASE}/api/v1${path}`, { headers, tags: { step } });
  readValid.add(res.status === 200);
  if (res.status !== 200) console.warn(`${path} ${res.status}`);
  return res;
}

function vnTime(ms) {
  return new Date(ms + 7 * 3600 * 1000).toISOString().replace('T', ' ').slice(0, 19);
}

export default function (data) {
  const auth = { Authorization: `Bearer ${tokens[__VU - 1]}` };
  read('/me/registration', auth, 'view');

  sleep(Math.max(0, (data.openAt - Date.now()) / 1000 + Math.random() * SPREAD_S));

  const res = http.post(`${BASE}/api/v1/me/applications`,
    JSON.stringify({ type: 'NEW', roomTypeId: ROOM_TYPE_ID, termId: TERM_ID }),
    { headers: { ...auth, 'Content-Type': 'application/json' }, tags: { step: 'create' } });
  const quotaFull = res.status === 409 && errorCode(res) === 'QUOTA_EXHAUSTED';
  createValid.add(res.status === 201 || quotaFull);
  if (res.status === 201) create201.add(1);
  else if (quotaFull) createQuota.add(1);
  else {
    createOther.add(1);
    console.warn(`create ${res.status}: ${String(res.body).slice(0, 200)}`);
  }
  if (res.status !== 201) return;

  const appId = res.json('id');
  read('/me/applications', auth, 'mine');
  const inv = read('/me/invoices', auth, 'mine');
  if (Math.random() >= PAY_RATIO) return;

  const invoice = inv.status === 200 ? inv.json().find((i) => i.applicationId === appId) : undefined;
  if (!invoice) {
    payValid.add(false);
    console.warn(`không thấy hóa đơn của đơn ${appId} (${inv.status})`);
    return;
  }
  const pay = http.post(`${BASE}/api/v1/payments/webhook/sepay`, JSON.stringify({
    id: `LT-${VUS}-${__VU}`,
    transferType: 'in',
    transferAmount: Number(invoice.remaining),
    content: `SEVQR ${invoice.code}`,
    transactionDate: vnTime(Date.now()),
    referenceCode: 'LOADTEST',
  }), {
    headers: { Authorization: `Apikey ${__ENV.WEBHOOK_KEY}`, 'Content-Type': 'application/json' },
    tags: { step: 'pay' },
  });
  payValid.add(pay.status === 200);
  if (pay.status === 200) payOk.add(1);
  else console.warn(`pay ${pay.status}: ${String(pay.body).slice(0, 200)}`);
}

export function handleSummary(data) {
  const out = { stdout: textSummary(data) };
  if (__ENV.OUT) out[__ENV.OUT] = JSON.stringify(data, null, 2);
  return out;
}

// Bảng ngắn cho người đọc; số đầy đủ nằm trong file OUT.
function textSummary(data) {
  const m = data.metrics;
  const v = (name, key) => (m[name] ? m[name].values[key] : 0);
  const ms = (x) => (x === undefined ? '-' : `${Math.round(x)} ms`);
  const lines = [`\nVU: ${VUS}   yêu cầu: ${v('http_reqs', 'count')}   yêu cầu/giây: ${v('http_reqs', 'rate').toFixed(1)}`,
    `5xx + lỗi mạng: ${(v('http_req_failed', 'rate') * 100).toFixed(2)}%`,
    `tạo đơn: 201=${v('create_201', 'count')}  409 hết suất=${v('create_409_quota', 'count')}  khác=${v('create_other', 'count')}`,
    `trả tiền thành công: ${v('pay_ok', 'count')}`];
  for (const step of ['view', 'create', 'mine', 'pay']) {
    const t = m[`http_req_duration{step:${step}}`];
    if (t && t.values.max !== undefined) {
      lines.push(`${step.padEnd(7)} p50 ${ms(t.values.med)}  p95 ${ms(t.values['p(95)'])}  p99 ${ms(t.values['p(99)'])}  max ${ms(t.values.max)}`);
    }
  }
  const bad = Object.entries(data.metrics).filter(([, x]) => x.thresholds && Object.values(x.thresholds).some((t) => !t.ok));
  lines.push(bad.length ? `NGƯỠNG KHÔNG ĐẠT: ${bad.map(([k]) => k).join(', ')}` : 'Mọi ngưỡng đạt.');
  return lines.join('\n') + '\n';
}
