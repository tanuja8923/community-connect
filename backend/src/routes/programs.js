const router = require('express').Router();
const { z } = require('zod');
const db = require('../db');
const requireAuth = require('../middleware/auth');
const { id, date, fail, notify } = require('../utils/common');

const program = z.object({
  title: z.string().trim().min(3).max(150),
  description: z.string().trim().min(5).max(3000),
  startDate: date, endDate: date,
  status: z.enum(['DRAFT', 'OPEN', 'CLOSED']).default('OPEN'),
}).refine(p => p.endDate >= p.startDate, { message: 'End date is before start date', path: ['endDate'] });

// Faculty may only touch their own programs; admin may touch all
async function owned(req) {
  const [[p]] = await db.query('SELECT * FROM programs WHERE id = ?', [id.parse(req.params.id)]);
  if (!p || (req.user.role === 'FACULTY' && p.faculty_id !== req.user.id)) throw fail(404, 'Program not found');
  return p;
}

router.get('/', requireAuth(), async (req, res) => {
  const { role, id: me } = req.user;
  const where = role === 'FACULTY' ? 'p.faculty_id = ?'
    : role === 'STUDENT' ? "(p.status = 'OPEN' OR pp.student_id IS NOT NULL)" : '1';
  const [rows] = await db.query(
    `SELECT p.id, p.title, p.description, DATE_FORMAT(p.start_date,'%Y-%m-%d') AS startDate,
       DATE_FORMAT(p.end_date,'%Y-%m-%d') AS endDate, p.status, u.name AS faculty,
       pp.student_id IS NOT NULL AS joined
     FROM programs p JOIN users u ON u.id = p.faculty_id
     LEFT JOIN program_participants pp ON pp.program_id = p.id AND pp.student_id = ?
     WHERE ${where} ORDER BY p.start_date DESC`, role === 'FACULTY' ? [me, me] : [me]);
  res.json(rows);
});

router.post('/', requireAuth('FACULTY', 'ADMIN'), async (req, res) => {
  const d = program.parse(req.body);
  let facultyId = req.user.id;
  if (req.user.role === 'ADMIN') {
    facultyId = id.parse(req.body.facultyId);
    const [[f]] = await db.query("SELECT 1 FROM users WHERE id=? AND role='FACULTY' AND status='ACTIVE'", [facultyId]);
    if (!f) throw fail(400, 'Choose an active faculty member');
  }
  const [r] = await db.query(
    'INSERT INTO programs (title, description, faculty_id, start_date, end_date, status) VALUES (?,?,?,?,?,?)',
    [d.title, d.description, facultyId, d.startDate, d.endDate, d.status]);
  res.status(201).json({ id: r.insertId });
});

router.put('/:id', requireAuth('FACULTY', 'ADMIN'), async (req, res) => {
  const p = await owned(req);
  const d = program.parse(req.body);
  await db.query('UPDATE programs SET title=?, description=?, start_date=?, end_date=?, status=? WHERE id=?',
    [d.title, d.description, d.startDate, d.endDate, d.status, p.id]);
  res.json({ message: 'Saved' });
});

router.post('/:id/join', requireAuth('STUDENT'), async (req, res) => {
  const programId = id.parse(req.params.id);
  const [[p]] = await db.query("SELECT faculty_id, title FROM programs WHERE id = ? AND status = 'OPEN'", [programId]);
  if (!p) throw fail(404, 'Program is not open');
  const [r] = await db.query('INSERT IGNORE INTO program_participants (program_id, student_id) VALUES (?,?)',
    [programId, req.user.id]);
  if (r.affectedRows) await notify(p.faculty_id, `${req.user.name} joined ${p.title}`);
  res.json({ message: 'Joined' });
});

router.get('/:id/participants', requireAuth('FACULTY', 'ADMIN'), async (req, res) => {
  const p = await owned(req);
  const [rows] = await db.query(
    `SELECT u.id, u.name, u.email, s.roll_no, s.semester, b.name AS branch
     FROM program_participants pp JOIN users u ON u.id = pp.student_id
     JOIN student_profiles s ON s.user_id = u.id JOIN branches b ON b.id = s.branch_id
     WHERE pp.program_id = ? ORDER BY u.name`, [p.id]);
  res.json(rows);
});

router.post('/:id/achievements', requireAuth('FACULTY'), async (req, res) => {
  const p = await owned(req);
  const d = z.object({ studentId: id, title: z.string().trim().min(3).max(150) }).parse(req.body);
  const [[member]] = await db.query('SELECT 1 FROM program_participants WHERE program_id=? AND student_id=?',
    [p.id, d.studentId]);
  if (!member) throw fail(404, 'Student is not in this program');
  await db.query('INSERT INTO achievements (student_id, title, awarded_on) VALUES (?,?,CURDATE())',
    [d.studentId, d.title]);
  await notify(d.studentId, `Achievement awarded: ${d.title}`);
  res.status(201).json({ message: 'Awarded' });
});

module.exports = router;
