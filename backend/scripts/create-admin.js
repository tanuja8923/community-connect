// Usage: ADMIN_EMAIL=a@x.edu ADMIN_PASSWORD=... npm run create-admin
const bcrypt = require('bcryptjs');
const db = require('../src/db');
(async () => {
  const { ADMIN_EMAIL, ADMIN_PASSWORD } = process.env;
  if (!ADMIN_EMAIL || !ADMIN_PASSWORD || ADMIN_PASSWORD.length < 8) {
    throw new Error('Set ADMIN_EMAIL and ADMIN_PASSWORD (8+ characters)');
  }
  await db.query(
    "INSERT INTO users (role,name,email,password_hash,email_verified,status) VALUES ('ADMIN','Admin',?,?,TRUE,'ACTIVE')",
    [ADMIN_EMAIL.toLowerCase(), await bcrypt.hash(ADMIN_PASSWORD, 12)]);
  console.log('Admin created');
  await db.end();
})().catch(e => { console.error(e.message); process.exit(1); });
