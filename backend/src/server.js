for (const k of ['DB_HOST', 'DB_USER', 'DB_NAME', 'JWT_SECRET', 'UNIVERSITY_DOMAIN']) {
  if (!process.env[k]) throw new Error(`Missing ${k} in .env`);
}
if (process.env.JWT_SECRET.length < 32) throw new Error('JWT_SECRET must be at least 32 characters');
const port = process.env.PORT || 4000;
require('./app').listen(port, () => console.log(`API running on port ${port}`));
