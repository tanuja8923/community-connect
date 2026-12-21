const nodemailer = require('nodemailer');
const sent = new Map(); // used by tests only

async function sendOtp(email, otp) {
  if (process.env.NODE_ENV === 'test') return void sent.set(email, otp);
  if (!process.env.SMTP_HOST) {
    if (process.env.NODE_ENV === 'production') throw new Error('SMTP is not configured');
    return console.log(`[DEV] OTP for ${email}: ${otp}`);
  }
  const transport = nodemailer.createTransport({
    host: process.env.SMTP_HOST, port: Number(process.env.SMTP_PORT),
    auth: { user: process.env.SMTP_USER, pass: process.env.SMTP_PASS },
  });
  await transport.sendMail({
    from: process.env.MAIL_FROM, to: email, subject: 'Community Connect verification code',
    text: `Your code is ${otp}. It expires in 10 minutes.`,
  });
}
module.exports = { sendOtp, sent };
