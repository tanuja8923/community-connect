const { z } = require('zod');
const db = require('../db');
const id = z.coerce.number().int().positive();
const date = z.string().date();
const fail = (status, message) => Object.assign(new Error(message), { status });
const notify = (userId, message, conn = db) =>
  conn.query('INSERT INTO notifications (user_id, message) VALUES (?,?)', [userId, message.slice(0, 255)]);
module.exports = { id, date, fail, notify };
