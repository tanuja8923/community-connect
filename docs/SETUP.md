# Backend setup (Module 1)
Needs Node.js 22+ and MySQL 8.
1. mysql -u root -p -e "CREATE DATABASE community_connect"
2. mysql -u root -p community_connect < backend/db/schema.sql
3. cd backend && npm install && cp .env.example .env   (edit DB details, JWT_SECRET, UNIVERSITY_DOMAIN)
4. ADMIN_EMAIL=... ADMIN_PASSWORD=... npm run create-admin
5. npm start
## Tests
Point .env at an EMPTY test database loaded with schema.sql, then: npm test
## API
GET  /api/branches
POST /api/auth/register   {role,name,email,password,branchId, rollNo,batchYear,semester | employeeId}
POST /api/auth/verify-otp {email,otp}
POST /api/auth/resend-otp {email}
POST /api/auth/login      {email,password} -> {token,user}
GET  /api/auth/me         Authorization: Bearer <token>

## Module 2 API (all need Authorization: Bearer <token>)
Programs: GET/POST /api/programs, PUT /api/programs/:id, POST /api/programs/:id/join,
          GET /api/programs/:id/participants, POST /api/programs/:id/achievements {studentId,title}
Activities: POST /api/activities (multipart: programId, categoryId | customCategory, title, description,
          activityDate, hours, photoMeta, photos[1-4], report), GET /api/activities?status=&programId=,
          GET /api/activities/:id, GET /api/activities/files/:fileId,
          PATCH /api/activities/:id/review {status,feedback}
Me:       GET /api/categories, /api/dashboard, /api/achievements, /api/notifications,
          PATCH /api/notifications/:id/read, GET/PATCH /api/profile
Admin:    GET/POST /api/admin/branches, PATCH /api/admin/branches/:id {name,active} (same for categories),
          GET /api/admin/users?role=&status=&branchId=&batchYear=&semester=,
          PATCH /api/admin/users/:id/status {status}

## Module 3 API
GET /api/reports/analytics                      (ADMIN)
GET /api/reports/export?format=pdf|xlsx         (ADMIN; FACULTY must pass their own programId)
    optional: programId, branchId, batchYear, semester, status, from, to
Note: PDF uses a Latin font, so Hindi text will not render in PDF (Excel handles it).

## Android app
1. Start the backend first (npm start). Without SMTP settings, the OTP is printed in that terminal.
2. Android Studio > Open > select the `android` folder. Let Gradle sync (needs internet).
   If it offers to upgrade the Android Gradle Plugin, choose "Don't remind me".
3. Emulator: nothing to change. Real phone: in android/gradle.properties set
   API_BASE_URL=http://<computer-IP>:4000/  (same WiFi; allow Node.js through the firewall), then Sync again.
4. Press Run, or Build > Build APK(s) for a debug APK. For the signed release APK see TESTING.md.
