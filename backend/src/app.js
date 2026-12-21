const express = require('express');
const helmet = require('helmet');
const { ZodError } = require('zod');
const db = require('./db');

const app = express();
app.use(helmet());
app.use(express.json({ limit: '100kb' }));

app.get('/api/branches', async (req, res) => {
  const [rows] = await db.query('SELECT id, name FROM branches WHERE active ORDER BY name');
  res.json(rows);
});
app.use('/api/auth', require('./routes/auth'));
app.use('/api/admin', require('./routes/admin'));
app.use('/api/programs', require('./routes/programs'));
app.use('/api/activities', require('./routes/activities'));
app.use('/api/reports', require('./routes/reports'));
app.use('/api', require('./routes/me'));

app.use((req, res) => res.status(404).json({ error: 'Not found' }));
app.use((err, req, res, next) => {
  if (err.status && err.status < 500 && !err.type) return res.status(err.status).json({ error: err.message });
  if (err instanceof ZodError) {
    return res.status(400).json({ error: err.issues.map(i => `${i.path.join('.')}: ${i.message}`).join(', ') });
  }
  if (err.code === 'ER_DUP_ENTRY') return res.status(409).json({ error: 'This value is already registered' });
  if (err.code === 'ER_NO_REFERENCED_ROW_2') return res.status(400).json({ error: 'Invalid branch' });
  if (err.type === 'entity.parse.failed') return res.status(400).json({ error: 'Invalid JSON' });
  if (err.name === 'MulterError') return res.status(400).json({ error: `Upload problem: ${err.message}` });
  console.error(err);
  res.status(500).json({ error: 'Something went wrong' });
});
module.exports = app;
