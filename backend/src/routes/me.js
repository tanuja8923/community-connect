const router = require('express').Router();
const { z } = require('zod');
const db = require('../db');
const requireAuth = require('../middleware/auth');
const { id, fail } = require('../utils/common');

router.get('/categories', requireAuth(), async (req, res) => {
  const [rows] = await db.query('SELECT id, name FROM categories WHERE active ORDER BY name');
  res.json(rows);
});

router.get('/profile', requireAuth('STUDENT'), async (req, res) => {
  const [[p]] = await db.query(
    `SELECT u.name, u.email, s.roll_no AS rollNo, s.batch_year AS batchYear, s.semester, b.name AS branch
     FROM users u JOIN student_profiles s ON s.user_id = u.id JOIN branches b ON b.id = s.branch_id
     WHERE u.id = ?`, [req.user.id]);
  res.json(p);
});

router.patch('/profile', requireAuth('STUDENT'), async (req, res) => {
  const d = z.object({ semester: z.number().int().min(1).max(12) }).parse(req.body);
  await db.query('UPDATE student_profiles SET semester = ? WHERE user_id = ?', [d.semester, req.user.id]);
  res.json({ message: 'Saved' });
});

router.get('/dashboard', requireAuth('STUDENT', 'FACULTY'), async (req, res) => {
  const student = req.user.role === 'STUDENT';
  const [[s]] = await db.query(
    `SELECT COUNT(*) AS total, COALESCE(SUM(a.status='PENDING'),0) AS pending,
       COALESCE(SUM(a.status='APPROVED'),0) AS approved, COALESCE(SUM(a.status='REJECTED'),0) AS rejected,
       COALESCE(SUM(IF(a.status='APPROVED', a.hours, 0)),0) AS approvedHours
     FROM activities a JOIN programs p ON p.id = a.program_id
     WHERE ${student ? 'a.student_id' : 'p.faculty_id'} = ?`, [req.user.id]);
  res.json(Object.fromEntries(Object.entries(s).map(([k, v]) => [k, Number(v)])));
});

router.get('/achievements', requireAuth('STUDENT'), async (req, res) => {
  const [rows] = await db.query(
    "SELECT id, title, DATE_FORMAT(awarded_on,'%Y-%m-%d') AS awardedOn FROM achievements WHERE student_id = ? ORDER BY id DESC",
    [req.user.id]);
  res.json(rows);
});

router.get('/notifications', requireAuth(), async (req, res) => {
  const [rows] = await db.query(
    'SELECT id, message, is_read AS isRead, created_at AS createdAt FROM notifications WHERE user_id = ? ORDER BY id DESC LIMIT 100',
    [req.user.id]);
  res.json(rows);
});

router.patch('/notifications/:id/read', requireAuth(), async (req, res) => {
  const [r] = await db.query('UPDATE notifications SET is_read = TRUE WHERE id = ? AND user_id = ?',
    [id.parse(req.params.id), req.user.id]);
  if (!r.affectedRows) throw fail(404, 'Not found');
  res.json({ message: 'Read' });
});

module.exports = router;
