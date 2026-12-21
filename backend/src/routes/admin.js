const router = require('express').Router();
const { z } = require('zod');
const db = require('../db');
const requireAuth = require('../middleware/auth');
const { id, fail, notify } = require('../utils/common');

router.use(requireAuth('ADMIN'));

// Branches and categories share the same add / rename / hide behaviour
for (const table of ['branches', 'categories']) {
  const name = z.string().trim().min(2).max(80);
  router.get(`/${table}`, async (req, res) => {
    const [rows] = await db.query(`SELECT id, name, active FROM ${table} ORDER BY name`);
    res.json(rows);
  });
  router.post(`/${table}`, async (req, res) => {
    const d = z.object({ name }).parse(req.body);
    const [r] = await db.query(`INSERT INTO ${table} (name) VALUES (?)`, [d.name]);
    res.status(201).json({ id: r.insertId });
  });
  router.patch(`/${table}/:id`, async (req, res) => {
    const d = z.object({ name: name.optional(), active: z.boolean().optional() }).parse(req.body);
    const [r] = await db.query(`UPDATE ${table} SET name = COALESCE(?, name), active = COALESCE(?, active) WHERE id = ?`,
      [d.name ?? null, d.active ?? null, id.parse(req.params.id)]);
    if (!r.affectedRows) throw fail(404, 'Not found');
    res.json({ message: 'Saved' });
  });
}

router.get('/users', async (req, res) => {
  const q = z.object({ role: z.enum(['STUDENT', 'FACULTY']), status: z.enum(['PENDING', 'ACTIVE', 'BLOCKED']).optional(),
    branchId: id.optional(), batchYear: id.optional(), semester: id.optional() }).parse(req.query);
  const where = ['u.role = ?'], args = [q.role];
  if (q.status) { where.push('u.status = ?'); args.push(q.status); }
  if (q.branchId) { where.push('COALESCE(s.branch_id, f.branch_id) = ?'); args.push(q.branchId); }
  if (q.batchYear) { where.push('s.batch_year = ?'); args.push(q.batchYear); }
  if (q.semester) { where.push('s.semester = ?'); args.push(q.semester); }
  const [rows] = await db.query(
    `SELECT u.id, u.name, u.email, u.status, u.email_verified, b.name AS branch,
            s.roll_no, s.batch_year, s.semester, f.employee_id
     FROM users u LEFT JOIN student_profiles s ON s.user_id = u.id
     LEFT JOIN faculty_profiles f ON f.user_id = u.id
     LEFT JOIN branches b ON b.id = COALESCE(s.branch_id, f.branch_id)
     WHERE ${where.join(' AND ')} ORDER BY u.name`, args);
  res.json(rows);
});

router.patch('/users/:id/status', async (req, res) => {
  const d = z.object({ status: z.enum(['ACTIVE', 'BLOCKED']) }).parse(req.body);
  const userId = id.parse(req.params.id);
  const [r] = await db.query("UPDATE users SET status = ? WHERE id = ? AND role <> 'ADMIN' AND email_verified",
    [d.status, userId]);
  if (!r.affectedRows) throw fail(404, 'Verified user not found');
  await notify(userId, d.status === 'ACTIVE' ? 'Your account is now active' : 'Your account was blocked');
  res.json({ message: 'Saved' });
});

module.exports = router;
