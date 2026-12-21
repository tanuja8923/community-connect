const multer = require('multer');
const crypto = require('crypto');
const fs = require('fs/promises');
const path = require('path');
const { fail } = require('./common');

const dir = path.resolve(process.env.UPLOAD_DIR || 'uploads');
const receive = multer({ storage: multer.memoryStorage(), limits: { fileSize: 5 * 1024 * 1024, files: 5, fieldSize: 20000 } })
  .fields([{ name: 'photos', maxCount: 4 }, { name: 'report', maxCount: 1 }]);

const starts = (buf, hex) => buf.subarray(0, hex.length / 2).toString('hex') === hex;
// Trust the file's own bytes, not the name or type sent by the client
function detect(file, kind) {
  const b = file.buffer, ext = path.extname(file.originalname).toLowerCase();
  if (kind === 'PHOTO' && starts(b, 'ffd8ff')) return ['.jpg', 'image/jpeg'];
  if (kind === 'PHOTO' && starts(b, '89504e470d0a1a0a')) return ['.png', 'image/png'];
  if (kind === 'REPORT' && starts(b, '25504446')) return ['.pdf', 'application/pdf'];
  if (kind === 'REPORT' && ext === '.docx' && starts(b, '504b0304') && b.includes('word/')) {
    return ['.docx', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'];
  }
  throw fail(400, kind === 'PHOTO' ? 'Photos must be JPG or PNG' : 'Report must be PDF or DOCX');
}

async function store(file, kind) {
  const [ext, mime] = detect(file, kind);
  const storedName = crypto.randomUUID() + ext;
  await fs.mkdir(dir, { recursive: true });
  await fs.writeFile(path.join(dir, storedName), file.buffer);
  return { storedName, mime, originalName: path.basename(file.originalname).slice(-255) };
}
module.exports = { receive, detect, store, dir };
