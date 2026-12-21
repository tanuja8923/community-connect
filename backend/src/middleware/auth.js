const jwt = require('jsonwebtoken');
const db = require('../db');

const requireAuth = (...roles) => async (req, res, next) => {
  const token = (req.headers.authorization || '').replace(/^Bearer /, '');
  let payload;
  try {
    payload = jwt.verify(token, process.env.JWT_SECRET, { algorithms: ['HS256'] });
  } catch {
    return res.status(401).json({ error: 'Please log in again' });
  }
  const [[user]] = await db.query('SELECT id, role, name, email, status FROM users WHERE id = ?', [payload.sub]);
  if (!user || user.status !== 'ACTIVE') return res.status(401).json({ error: 'Account is not active' });
  if (roles.length && !roles.includes(user.role)) return res.status(403).json({ error: 'Not allowed for your role' });
  req.user = user;
  next();
};
module.exports = requireAuth;
