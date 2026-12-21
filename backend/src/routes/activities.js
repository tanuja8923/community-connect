const router = require('express').Router();
const path = require('path');
const fs = require('fs/promises');
const { z } = require('zod');
const db = require('../db');
const requireAuth = require('../middleware/auth');
const { receive, detect, store, dir } = require('../utils/upload');
const { id, date, fail, notify } = require('../utils/common');

const submission = z.object({
  programId: id,
  categoryId: id.optional(),
  customCategory: z.string().trim().min(2).max(80).optional(),
  title: z.string().trim().min(3).max(150),
  description: z.string().trim().min(10).max(3000),
  activityDate: date,
  hours: z.coerce.number().min(0.5).max(24),
  // JSON array, one entry per photo, same order
  photoMeta: z.string().default('[]'),
}).refine(d => !d.categoryId !== !d.customCategory, { message: 'Choose a category or enter Other', path: ['categoryId'] });

const meta = z.array(z.object({
  source: z.enum(['CAMERA', 'UPLOAD']),
  latitude: z.number().min(-90).max(90).optional(),
  longitude: z.number().min(-180).max(180).optional(),
  accuracy: z.number().nonnegative().optional(),
  capturedAt: z.string().datetime().optional(),
}));

router.post('/', requireAuth('STUDENT'), receive, async (req, res) => {
  const d = submission.parse(req.body);
  let info;
  try { info = meta.parse(JSON.parse(d.photoMeta)); }
  catch { throw fail(400, 'Invalid photo details'); }
  const photos = req.files?.photos || [], report = req.files?.report?.[0];
  if (!photos.length) throw fail(400, 'Add at least one photo');
  photos.forEach(f => detect(f, 'PHOTO'));
  if (report) detect(report, 'REPORT');
  if (d.activityDate > new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' })) {
    throw fail(400, 'Activity date cannot be in the future');
  }
  const [[p]] = await db.query(
    `SELECT p.faculty_id FROM programs p JOIN program_participants pp ON pp.program_id = p.id
     WHERE p.id = ? AND pp.student_id = ? AND p.status = 'OPEN'`, [d.programId, req.user.id]);
  if (!p) throw fail(400, 'Join an open program first');
  if (d.categoryId) {
    const [[c]] = await db.query('SELECT 1 FROM categories WHERE id = ? AND active', [d.categoryId]);
    if (!c) throw fail(400, 'Invalid category');
  }

  const conn = await db.getConnection();
  const written = [];
  try {
    await conn.beginTransaction();
    const [r] = await conn.query(
      `INSERT INTO activities (student_id, program_id, category_id, custom_category, title, description, activity_date, hours)
       VALUES (?,?,?,?,?,?,?,?)`,
      [req.user.id, d.programId, d.categoryId ?? null, d.customCategory ?? null, d.title, d.description, d.activityDate, d.hours]);
    const files = [...photos.map((f, i) => [f, 'PHOTO', info[i] || { source: 'UPLOAD' }]),
      ...(report ? [[report, 'REPORT', { source: 'UPLOAD' }]] : [])];
    for (const [file, kind, m] of files) {
      const s = await store(file, kind);
      written.push(s.storedName);
      await conn.query(
        `INSERT INTO activity_files (activity_id, kind, source, stored_name, original_name, mime_type,
           latitude, longitude, accuracy_m, captured_at) VALUES (?,?,?,?,?,?,?,?,?,?)`,
        [r.insertId, kind, m.source, s.storedName, s.originalName, s.mime, m.latitude ?? null,
          m.longitude ?? null, m.accuracy ?? null, m.capturedAt ? new Date(m.capturedAt) : null]);
    }
    await notify(p.faculty_id, `New submission from ${req.user.name}: ${d.title}`, conn);
    await conn.commit();
    res.status(201).json({ id: r.insertId });
  } catch (e) {
    await conn.rollback();
    await Promise.all(written.map(n => fs.rm(path.join(dir, n), { force: true })));
    throw e;
  } finally {
    conn.release();
  }
});

// Each role sees only what it is allowed to see
const scope = user => user.role === 'STUDENT' ? ['a.student_id = ?', [user.id]]
  : user.role === 'FACULTY' ? ['p.faculty_id = ?', [user.id]] : ['1', []];

const SELECT = `SELECT a.id, a.title, a.description, DATE_FORMAT(a.activity_date,'%Y-%m-%d') AS activityDate,
  a.hours, a.status, a.feedback, COALESCE(c.name, a.custom_category) AS category,
  p.id AS programId, p.title AS program, u.name AS student
  FROM activities a JOIN programs p ON p.id = a.program_id JOIN users u ON u.id = a.student_id
  LEFT JOIN categories c ON c.id = a.category_id`;

router.get('/', requireAuth(), async (req, res) => {
  const q = z.object({ status: z.enum(['PENDING', 'APPROVED', 'REJECTED']).optional(), programId: id.optional() })
    .parse(req.query);
  let [where, args] = scope(req.user);
  if (q.status) { where += ' AND a.status = ?'; args.push(q.status); }
  if (q.programId) { where += ' AND a.program_id = ?'; args.push(q.programId); }
  const [rows] = await db.query(`${SELECT} WHERE ${where} ORDER BY a.created_at DESC`, args);
  res.json(rows);
});

router.get('/:id', requireAuth(), async (req, res) => {
  const [where, args] = scope(req.user);
  const [[a]] = await db.query(`${SELECT} WHERE a.id = ? AND ${where}`, [id.parse(req.params.id), ...args]);
  if (!a) throw fail(404, 'Activity not found');
  const [files] = await db.query(
    `SELECT id, kind, source, original_name AS name, mime_type AS mimeType, latitude, longitude,
       accuracy_m AS accuracy, captured_at AS capturedAt FROM activity_files WHERE activity_id = ?`, [a.id]);
  res.json({ ...a, files });
});

router.get('/files/:id', requireAuth(), async (req, res) => {
  const [where, args] = scope(req.user);
  const [[f]] = await db.query(
    `SELECT f.stored_name, f.mime_type FROM activity_files f JOIN activities a ON a.id = f.activity_id
     JOIN programs p ON p.id = a.program_id WHERE f.id = ? AND ${where}`, [id.parse(req.params.id), ...args]);
  if (!f) throw fail(404, 'File not found');
  res.type(f.mime_type).sendFile(path.join(dir, f.stored_name));
});

router.patch('/:id/review', requireAuth('FACULTY'), async (req, res) => {
  const d = z.object({ status: z.enum(['APPROVED', 'REJECTED']), feedback: z.string().trim().max(1000).optional() })
    .parse(req.body);
  if (d.status === 'REJECTED' && !d.feedback) throw fail(400, 'Feedback is required when rejecting');
  const activityId = id.parse(req.params.id);
  const [[a]] = await db.query(
    `SELECT a.student_id, a.title FROM activities a JOIN programs p ON p.id = a.program_id
     WHERE a.id = ? AND p.faculty_id = ?`, [activityId, req.user.id]);
  if (!a) throw fail(404, 'Activity not found');
  const [r] = await db.query(
    `UPDATE activities SET status=?, feedback=?, reviewed_by=?, reviewed_at=NOW() WHERE id=? AND status='PENDING'`,
    [d.status, d.feedback || null, req.user.id, activityId]);
  if (!r.affectedRows) throw fail(409, 'Already reviewed');
  await notify(a.student_id, `${a.title} was ${d.status.toLowerCase()}`);
  res.json({ message: 'Saved' });
});

module.exports = router;
