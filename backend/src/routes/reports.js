const router = require('express').Router();
const { z } = require('zod');
const ExcelJS = require('exceljs');
const PDFDocument = require('pdfkit');
const db = require('../db');
const requireAuth = require('../middleware/auth');
const { id, date, fail } = require('../utils/common');

const FOOTER = ['\u00a9 2026 Community Connect. All Rights Reserved.',
  'Developed by Tanuja (2401010100) & Yashi Agarwal (2401010109)'];

const filters = z.object({
  format: z.enum(['pdf', 'xlsx']),
  programId: id.optional(), branchId: id.optional(), batchYear: id.optional(), semester: id.optional(),
  status: z.enum(['PENDING', 'APPROVED', 'REJECTED']).optional(), from: date.optional(), to: date.optional(),
});

router.get('/analytics', requireAuth('ADMIN'), async (req, res) => {
  const one = async sql => (await db.query(sql))[0];
  const [totals] = await one(`SELECT
    (SELECT COUNT(*) FROM users WHERE role='STUDENT' AND status='ACTIVE') AS students,
    (SELECT COUNT(*) FROM users WHERE role='FACULTY' AND status='ACTIVE') AS faculty,
    (SELECT COUNT(*) FROM users WHERE role='FACULTY' AND status='PENDING' AND email_verified) AS pendingFaculty,
    (SELECT COUNT(*) FROM programs) AS programs,
    (SELECT COUNT(*) FROM activities) AS activities,
    (SELECT COALESCE(SUM(hours),0) FROM activities WHERE status='APPROVED') AS approvedHours`);
  const count = async sql => (await one(sql)).map(r => ({ label: r.label, value: Number(r.value) }));
  res.json({
    totals: Object.fromEntries(Object.entries(totals).map(([k, v]) => [k, Number(v)])),
    byStatus: await count('SELECT status AS label, COUNT(*) AS value FROM activities GROUP BY status'),
    byCategory: await count(`SELECT COALESCE(c.name,'Other') AS label, COUNT(*) AS value FROM activities a
      LEFT JOIN categories c ON c.id=a.category_id GROUP BY label ORDER BY value DESC`),
    byBranch: await count(`SELECT b.name AS label, COUNT(*) AS value FROM activities a
      JOIN student_profiles s ON s.user_id=a.student_id JOIN branches b ON b.id=s.branch_id
      GROUP BY b.name ORDER BY value DESC`),
  });
});

router.get('/export', requireAuth('ADMIN', 'FACULTY'), async (req, res) => {
  const q = filters.parse(req.query);
  const where = ['1=1'], args = [];
  const add = (sql, v) => { if (v !== undefined) { where.push(sql); args.push(v); } };
  if (req.user.role === 'FACULTY') {
    if (!q.programId) throw fail(400, 'Choose a program');
    const [[own]] = await db.query('SELECT 1 FROM programs WHERE id=? AND faculty_id=?', [q.programId, req.user.id]);
    if (!own) throw fail(404, 'Program not found');
  }
  add('a.program_id=?', q.programId); add('s.branch_id=?', q.branchId); add('s.batch_year=?', q.batchYear);
  add('s.semester=?', q.semester); add('a.status=?', q.status);
  add('a.activity_date>=?', q.from); add('a.activity_date<=?', q.to);
  const [rows] = await db.query(
    `SELECT u.name AS student, s.roll_no AS roll, b.name AS branch, s.semester, p.title AS program,
       a.title, COALESCE(c.name, a.custom_category) AS category,
       DATE_FORMAT(a.activity_date,'%d-%m-%Y') AS date, a.hours, a.status
     FROM activities a JOIN users u ON u.id=a.student_id JOIN student_profiles s ON s.user_id=u.id
     JOIN branches b ON b.id=s.branch_id JOIN programs p ON p.id=a.program_id
     LEFT JOIN categories c ON c.id=a.category_id
     WHERE ${where.join(' AND ')} ORDER BY p.title, s.roll_no, a.activity_date`, args);
  const approved = rows.filter(r => r.status === 'APPROVED').reduce((t, r) => t + Number(r.hours), 0);
  const summary = `Records: ${rows.length}    Approved hours: ${approved}`;
  res.attachment(`community-connect-report.${q.format}`);
  if (q.format === 'xlsx') await excel(res, rows, summary);
  else pdf(res, rows, summary);
});

async function excel(res, rows, summary) {
  const book = new ExcelJS.Workbook();
  const sheet = book.addWorksheet('Activities', { views: [{ state: 'frozen', ySplit: 1 }] });
  const cols = [['Student', 'student', 22], ['Roll No', 'roll', 15], ['Branch', 'branch', 14], ['Sem', 'semester', 6],
    ['Program', 'program', 25], ['Activity', 'title', 30], ['Category', 'category', 18], ['Date', 'date', 12],
    ['Hours', 'hours', 8], ['Status', 'status', 11]];
  sheet.columns = cols.map(([header, key, width]) => ({ header, key, width }));
  rows.forEach(r => sheet.addRow({ ...r, hours: Number(r.hours) }));
  sheet.getRow(1).font = { bold: true };
  sheet.addRow([]);
  [summary, ...FOOTER].forEach(t => sheet.addRow([t]));
  await book.xlsx.write(res);
  res.end();
}

function pdf(res, rows, summary) {
  const doc = new PDFDocument({ size: 'A4', layout: 'landscape', margin: 36, bufferPages: true });
  doc.pipe(res);
  doc.font('Helvetica-Bold').fontSize(16).text('Community Connect: Activity Report');
  doc.font('Helvetica').fontSize(10).text(summary).moveDown();
  const widths = [105, 80, 70, 30, 105, 125, 80, 60, 35, 60];
  const bottom = doc.page.height - 70;
  let y = doc.y;
  const line = (cells, bold) => {
    doc.font(bold ? 'Helvetica-Bold' : 'Helvetica').fontSize(8);
    const height = Math.max(...cells.map((c, i) => doc.heightOfString(String(c), { width: widths[i] - 4 }))) + 6;
    if (y + height > bottom) { doc.addPage(); y = 36; if (!bold) line(header, true); doc.font('Helvetica').fontSize(8); }
    let x = 36;
    cells.forEach((c, i) => { doc.text(String(c), x, y, { width: widths[i] - 4 }); x += widths[i]; });
    y += height;
    doc.moveTo(36, y - 3).lineTo(x, y - 3).strokeColor('#cccccc').stroke();
  };
  const header = ['Student', 'Roll No', 'Branch', 'Sem', 'Program', 'Activity', 'Category', 'Date', 'Hrs', 'Status'];
  line(header, true);
  rows.forEach(r => line([r.student, r.roll, r.branch, r.semester, r.program, r.title, r.category, r.date, Number(r.hours), r.status]));
  const { count } = doc.bufferedPageRange();
  for (let i = 0; i < count; i++) {
    doc.switchToPage(i);
    doc.page.margins.bottom = 0; // allow footer inside the margin without a new page
    doc.font('Helvetica').fontSize(8).fillColor('#666666');
    FOOTER.forEach((t, n) => doc.text(t, 36, doc.page.height - 45 + n * 11, { width: doc.page.width - 72, align: 'center' }));
  }
  doc.end();
}
module.exports = router;
