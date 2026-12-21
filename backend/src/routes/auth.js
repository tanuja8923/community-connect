const router = require('express').Router();
const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const crypto = require('crypto');
const rateLimit = require('express-rate-limit');
const { z } = require('zod');
const db = require('../db');
const { sendOtp } = require('../utils/mailer');
const requireAuth = require('../middleware/auth');

router.use(rateLimit({ windowMs: 15 * 60 * 1000, limit: 100, skip: () => process.env.NODE_ENV === 'test' }));

const email = z.string().trim().toLowerCase().email().max(190);
const base = {
  name: z.string().trim().min(2).max(120),
  email,
  password: z.string().min(8).max(72),
  branchId: z.number().int().positive(),
};
const registerSchema = z.discriminatedUnion('role', [
  z.object({ ...base, role: z.literal('STUDENT'), rollNo: z.string().trim().min(3).max(30),
    batchYear: z.number().int().min(2000).max(2100), semester: z.number().int().min(1).max(12) }),
  z.object({ ...base, role: z.literal('FACULTY'), employeeId: z.string().trim().min(2).max(30) }),
]);

async function issueOtp(userId, address) {
  const otp = String(crypto.randomInt(0, 1000000)).padStart(6, '0');
  await db.query(
    `REPLACE INTO email_otps (user_id, otp_hash, expires_at, attempts)
     VALUES (?, ?, DATE_ADD(NOW(), INTERVAL 10 MINUTE), 0)`,
    [userId, await bcrypt.hash(otp, 10)]);
  await sendOtp(address, otp);
}

router.post('/register', async (req, res) => {
  const d = registerSchema.parse(req.body);
  const domain = (d.role === 'FACULTY' && process.env.FACULTY_DOMAIN) || process.env.UNIVERSITY_DOMAIN;
  if (d.email.split('@')[1] !== domain.toLowerCase()) {
    return res.status(400).json({ error: 'Use your university email address' });
  }
  const [[branch]] = await db.query('SELECT id FROM branches WHERE id = ? AND active', [d.branchId]);
  if (!branch) return res.status(400).json({ error: 'Invalid branch' });
  const hash = await bcrypt.hash(d.password, 12);
  const conn = await db.getConnection();
  let userId;
  try {
    await conn.beginTransaction();
    const [r] = await conn.query('INSERT INTO users (role, name, email, password_hash) VALUES (?,?,?,?)',
      [d.role, d.name, d.email, hash]);
    userId = r.insertId;
    if (d.role === 'STUDENT') {
      await conn.query('INSERT INTO student_profiles VALUES (?,?,?,?,?)',
        [userId, d.rollNo, d.branchId, d.batchYear, d.semester]);
    } else {
      await conn.query('INSERT INTO faculty_profiles VALUES (?,?,?)', [userId, d.employeeId, d.branchId]);
    }
    await conn.commit();
  } catch (e) {
    await conn.rollback();
    throw e;
  } finally {
    conn.release();
  }
  await issueOtp(userId, d.email);
  res.status(201).json({ message: 'Verification code sent to your email' });
});

router.post('/resend-otp', async (req, res) => {
  const d = z.object({ email }).parse(req.body);
  const [[u]] = await db.query(
    `SELECT u.id, TIMESTAMPDIFF(SECOND, NOW(), o.expires_at) AS remaining
     FROM users u LEFT JOIN email_otps o ON o.user_id = u.id
     WHERE u.email = ? AND u.email_verified = FALSE`, [d.email]);
  // one code per minute
  if (u && (u.remaining === null || u.remaining < 540)) await issueOtp(u.id, d.email);
  res.json({ message: 'If the account needs verification, a code has been sent' });
});

router.post('/verify-otp', async (req, res) => {
  const d = z.object({ email, otp: z.string().regex(/^\d{6}$/) }).parse(req.body);
  const bad = () => res.status(400).json({ error: 'Invalid or expired code' });
  const [[row]] = await db.query(
    `SELECT u.id, u.role, o.otp_hash FROM users u JOIN email_otps o ON o.user_id = u.id
     WHERE u.email = ? AND o.expires_at > NOW()`, [d.email]);
  if (!row) return bad();
  // count the attempt atomically before comparing
  const [upd] = await db.query('UPDATE email_otps SET attempts = attempts + 1 WHERE user_id = ? AND attempts < 5', [row.id]);
  if (!upd.affectedRows || !(await bcrypt.compare(d.otp, row.otp_hash))) return bad();
  const status = row.role === 'STUDENT' ? 'ACTIVE' : 'PENDING';
  await db.query('UPDATE users SET email_verified = TRUE, status = ? WHERE id = ?', [status, row.id]);
  await db.query('DELETE FROM email_otps WHERE user_id = ?', [row.id]);
  res.json({ message: status === 'ACTIVE' ? 'Verified. You can log in' : 'Verified. Wait for admin approval' });
});

router.post('/login', async (req, res) => {
  const d = z.object({ email, password: z.string().max(72) }).parse(req.body);
  const [[u]] = await db.query('SELECT * FROM users WHERE email = ?', [d.email]);
  if (!u || !(await bcrypt.compare(d.password, u.password_hash))) {
    return res.status(401).json({ error: 'Wrong email or password' });
  }
  if (!u.email_verified) return res.status(403).json({ error: 'Verify your email first' });
  if (u.status !== 'ACTIVE') {
    return res.status(403).json({ error: u.status === 'PENDING' ? 'Waiting for admin approval' : 'Account blocked' });
  }
  const token = jwt.sign({ sub: String(u.id) }, process.env.JWT_SECRET, { expiresIn: '7d' });
  res.json({ token, user: { id: u.id, name: u.name, email: u.email, role: u.role } });
});

router.get('/me', requireAuth(), (req, res) => res.json(req.user));

module.exports = router;
