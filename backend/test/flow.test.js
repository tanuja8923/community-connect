const test = require('node:test');
const assert = require('node:assert');
const bcrypt = require('bcryptjs');
process.env.NODE_ENV = 'test';
process.env.UPLOAD_DIR = require('fs').mkdtempSync(require('os').tmpdir() + '/cc-');
const app = require('../src/app');
const db = require('../src/db');
const { sent } = require('../src/utils/mailer');

let server, url;
test.before(() => { server = app.listen(0); url = `http://127.0.0.1:${server.address().port}/api`; });
test.after(async () => { server.close(); await db.end(); });

async function call(method, path, token, body) {
  const form = body instanceof FormData;
  const r = await fetch(url + path, {
    method,
    headers: { ...(!form && { 'content-type': 'application/json' }), ...(token && { authorization: `Bearer ${token}` }) },
    body: form ? body : body && JSON.stringify(body),
  });
  const json = r.headers.get('content-type')?.includes('json');
  return { status: r.status, body: json ? await r.json() : Buffer.from(await r.arrayBuffer()) };
}
const password = 'Passw0rd!123';
const mail = n => `${n}@${process.env.UNIVERSITY_DOMAIN}`;
const login = async email => (await call('POST', '/auth/login', null, { email, password })).body.token;
async function register(extra) {
  assert.equal((await call('POST', '/auth/register', null, { password, branchId: 2, name: 'User', ...extra })).status, 201);
  await call('POST', '/auth/verify-otp', null, { email: extra.email, otp: sent.get(extra.email) });
}
const student = (n, roll) => register({ role: 'STUDENT', email: mail(n), rollNo: roll, batchYear: 2024, semester: 5 });
const jpg = Buffer.from('ffd8ffe000104a464946', 'hex');
function form(programId, photo, extra = {}) {
  const f = new FormData();
  const fields = { programId, title: 'Tree drive', description: 'Planted trees near campus', activityDate: '2026-01-10',
    hours: 3, customCategory: 'Plantation',
    photoMeta: JSON.stringify([{ source: 'CAMERA', latitude: 27.18, longitude: 78.01, accuracy: 8, capturedAt: '2026-01-10T05:00:00Z' }]), ...extra };
  for (const [k, v] of Object.entries(fields)) f.append(k, String(v));
  if (photo) f.append('photos', new Blob([photo]), 'p.jpg');
  return f;
}

test('full flow with permission checks', async () => {
  await db.query("INSERT INTO users (role,name,email,password_hash,email_verified,status) VALUES ('ADMIN','Admin',?,?,TRUE,'ACTIVE')",
    [mail('boss'), await bcrypt.hash(password, 4)]);
  const admin = await login(mail('boss'));

  const added = await call('POST', '/admin/branches', admin, { name: 'ME' });
  assert.equal(added.status, 201);
  assert.equal((await call('PATCH', `/admin/branches/${added.body.id}`, admin, { name: 'Mechanical', active: false })).status, 200);
  assert.ok(!(await call('GET', '/branches')).body.some(b => b.id === added.body.id));

  await register({ role: 'FACULTY', email: mail('prof'), employeeId: 'E100' });
  await register({ role: 'FACULTY', email: mail('other'), employeeId: 'E101' });
  const pending = (await call('GET', '/admin/users?role=FACULTY&status=PENDING', admin)).body;
  for (const u of pending) await call('PATCH', `/admin/users/${u.id}/status`, admin, { status: 'ACTIVE' });
  const prof = await login(mail('prof')), other = await login(mail('other'));

  await student('amit.cse2024', 'S100');
  await student('riya.cse2024', 'S101');
  const s1 = await login(mail('amit.cse2024')), s2 = await login(mail('riya.cse2024'));
  assert.equal((await call('GET', '/admin/users?role=STUDENT', s1)).status, 403);

  const program = { title: 'Green Agra', description: 'Plantation drive', startDate: '2026-01-01', endDate: '2026-12-31' };
  assert.equal((await call('POST', '/programs', s1, program)).status, 403);
  const pid = (await call('POST', '/programs', prof, program)).body.id;
  const profId = pending.find(u => u.email === mail('prof')).id;
  assert.equal((await call('POST', '/programs', admin, program)).status, 400);
  assert.equal((await call('POST', '/programs', admin, { ...program, facultyId: profId })).status, 201);
  assert.equal((await call('PUT', `/programs/${pid}`, other, program)).status, 404);

  assert.equal((await call('POST', '/activities', s1, form(pid, jpg))).status, 400); // not joined
  await call('POST', `/programs/${pid}/join`, s1);
  assert.equal((await call('POST', '/activities', s1, form(pid, null))).status, 400);
  assert.equal((await call('POST', '/activities', s1, form(pid, Buffer.from('not an image')))).status, 400);
  assert.equal((await call('POST', '/activities', s1, form(pid, jpg, { activityDate: '2999-01-01' }))).status, 400);
  const sub = await call('POST', '/activities', s1, form(pid, jpg));
  assert.equal(sub.status, 201, JSON.stringify(sub.body));
  const aid = sub.body.id;

  const detail = (await call('GET', `/activities/${aid}`, prof)).body;
  assert.equal(Number(detail.files[0].latitude), 27.18);
  const fid = detail.files[0].id;
  assert.deepEqual((await call('GET', `/activities/files/${fid}`, s1)).body, jpg);
  for (const t of [s2, other]) {
    assert.equal((await call('GET', `/activities/${aid}`, t)).status, 404);
    assert.equal((await call('GET', `/activities/files/${fid}`, t)).status, 404);
  }

  assert.equal((await call('PATCH', `/activities/${aid}/review`, prof, { status: 'REJECTED' })).status, 400);
  assert.equal((await call('PATCH', `/activities/${aid}/review`, other, { status: 'APPROVED' })).status, 404);
  assert.equal((await call('PATCH', `/activities/${aid}/review`, prof, { status: 'APPROVED' })).status, 200);
  assert.equal((await call('PATCH', `/activities/${aid}/review`, prof, { status: 'APPROVED' })).status, 409);
  assert.equal((await call('GET', '/dashboard', s1)).body.approvedHours, 3);
  assert.ok((await call('GET', '/notifications', s1)).body.some(n => n.message.includes('approved')));

  const stats = await call('GET', '/reports/analytics', admin);
  assert.equal(stats.body.totals.approvedHours, 3);
  assert.equal((await call('GET', '/reports/analytics', prof)).status, 403);
  const xlsx = await call('GET', `/reports/export?format=xlsx&programId=${pid}`, prof);
  assert.equal(xlsx.status, 200);
  const book = new (require('exceljs').Workbook)();
  await book.xlsx.load(xlsx.body);
  assert.equal(book.worksheets[0].getRow(2).getCell(2).value, 'S100');
  // enough rows to force a second PDF page
  for (let n = 0; n < 40; n++) assert.equal((await call('POST', '/activities', s1, form(pid, jpg))).status, 201);
  const pdf = await call('GET', '/reports/export?format=pdf', admin);
  assert.equal(pdf.body.subarray(0, 4).toString(), '%PDF');
  require('fs').writeFileSync('/tmp/report.pdf', pdf.body);
  assert.equal((await call('GET', '/reports/export?format=pdf', prof)).status, 400);
  assert.equal((await call('GET', `/reports/export?format=pdf&programId=${pid}`, other)).status, 404);
  assert.equal((await call('GET', '/reports/export?format=pdf', s1)).status, 403);
});
