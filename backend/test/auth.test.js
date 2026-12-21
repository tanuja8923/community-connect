// Run against an empty test database loaded with db/schema.sql
const test = require('node:test');
const assert = require('node:assert');
process.env.NODE_ENV = 'test';
const app = require('../src/app');
const db = require('../src/db');
const { sent } = require('../src/utils/mailer');

let server, url;
test.before(() => { server = app.listen(0); url = `http://127.0.0.1:${server.address().port}/api`; });
test.after(async () => { server.close(); await db.end(); });

const call = async (path, body, token) => {
  const r = await fetch(url + path, {
    method: body ? 'POST' : 'GET',
    headers: { 'content-type': 'application/json', ...(token && { authorization: `Bearer ${token}` }) },
    body: body && JSON.stringify(body),
  });
  return { status: r.status, body: await r.json() };
};
const at = n => `${n}@${process.env.UNIVERSITY_DOMAIN}`;
const password = 'Passw0rd!123';
const student = { role: 'STUDENT', name: 'Test Student', email: at('s1'), password, branchId: 1, rollNo: 'R001', batchYear: 2024, semester: 5 };
const wrong = otp => (otp === '000000' ? '111111' : '000000');

test('rejects outside email and admin self-registration', async () => {
  assert.equal((await call('/auth/register', { ...student, email: 'x@gmail.com' })).status, 400);
  assert.equal((await call('/auth/register', { ...student, role: 'ADMIN' })).status, 400);
});

test('student: register, verify, login, me', async () => {
  assert.equal((await call('/auth/register', student)).status, 201);
  assert.equal((await call('/auth/register', student)).status, 409);
  const creds = { email: student.email, password };
  assert.equal((await call('/auth/login', creds)).status, 403);
  const otp = sent.get(student.email);
  assert.equal((await call('/auth/verify-otp', { email: student.email, otp: wrong(otp) })).status, 400);
  assert.equal((await call('/auth/verify-otp', { email: student.email, otp })).status, 200);
  assert.equal((await call('/auth/login', { ...creds, password: 'nope-nope' })).status, 401);
  const login = await call('/auth/login', creds);
  assert.equal(login.status, 200);
  assert.equal((await call('/auth/me', null, login.body.token)).body.role, 'STUDENT');
  assert.equal((await call('/auth/me')).status, 401);
});

test('faculty stays pending; OTP locks after 5 wrong attempts', async () => {
  const f = { role: 'FACULTY', name: 'Test Faculty', email: at('f1'), password, branchId: 1, employeeId: 'E001' };
  await call('/auth/register', f);
  assert.equal((await call('/auth/verify-otp', { email: f.email, otp: sent.get(f.email) })).status, 200);
  assert.equal((await call('/auth/login', { email: f.email, password })).status, 403);

  const s = { ...student, email: at('s2'), rollNo: 'R002' };
  await call('/auth/register', s);
  const otp = sent.get(s.email);
  for (let i = 0; i < 5; i++) await call('/auth/verify-otp', { email: s.email, otp: wrong(otp) });
  assert.equal((await call('/auth/verify-otp', { email: s.email, otp })).status, 400);
});
