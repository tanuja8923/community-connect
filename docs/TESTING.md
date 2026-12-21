# Testing
## Backend (automated)
Point backend/.env at an EMPTY test database with db/schema.sql loaded, then `npm test`.

## App (manual, on a real phone)
1. Admin: create it with `npm run create-admin`, log in.
2. Faculty: register, verify OTP. Admin > Users > Faculty > Approve.
3. Faculty: create a program.
4. Student: register, verify, Programs > Join.
5. Student: submit with a camera photo (location on) and a PDF report.
6. Student: submit with location off and an uploaded photo.
7. Faculty: Reviews > open > check photos and save report > reject without feedback (must fail) > approve.
8. Student: check status, feedback, alerts, hours on Home.
9. Faculty: award an achievement; save program PDF and Excel.
10. Admin: analytics, filtered PDF/Excel, add/rename/hide a branch, block a user.
11. Every screen: footer visible and not covering content; rotate the phone; turn off WiFi and check the error and Retry.

# Signed release APK
1. Android Studio > Build > Generate Signed App Bundle / APK > APK > Create new keystore.
2. Pick "release". The APK is in app/release/ (or the folder you choose).
Keep the keystore and passwords safe and private: updates need the same key.
For local testing the server is http, so keep ALLOW_HTTP=true. After hosting with https,
set API_BASE_URL to the https address, ALLOW_HTTP=false, and build again.
