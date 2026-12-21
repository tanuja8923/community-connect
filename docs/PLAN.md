# Community Connect: architecture and roadmap

## Architecture
Android (Compose screen -> ViewModel/StateFlow -> Repository -> Retrofit, DataStore for JWT)
  -> HTTPS/JSON -> Express (routes -> middleware: JWT, role, validation) -> MySQL
Uploads are stored outside the web root and served only through authenticated endpoints.

## Folder structure
community-connect/
  backend/
    db/schema.sql
    src/{app.js,server.js,db.js,routes/,middleware/,utils/}
    scripts/create-admin.js
    test/
  android/                      (from module 4)
    app/src/main/java/com/communityconnect/
      data/{api,repository,local}
      ui/{theme,components/AppFooter.kt,auth,student,faculty,admin}
      navigation/  util/{camera,location}
  docs/

## Database
users (1-1) student_profiles / faculty_profiles -> branches
programs -> faculty; program_participants (program, student)
activities -> participant, category or custom_category -> activity_files (photo/report + GPS)
notifications, achievements, email_otps

## Security rules
- bcrypt password hashes; OTP hashed, 10 minute expiry, 5 attempts
- Only university email domain may register; ADMIN cannot self-register
- Faculty accounts stay PENDING until an admin approves them
- Role is re-read from the database on every request

## Roadmap (a module is done only after its tests pass)
1. Backend auth (register, OTP, login, roles)
2. Backend programs, activities, uploads, review, notifications
3. Backend admin, analytics, PDF/Excel reports, API docs
4. Android base: theme, splash, navigation, footer, auth screens
5. Student screens incl. CameraX and GPS
6. Faculty screens
7. Admin screens
8. CI build (GitHub Actions), signed release APK, setup and testing guides

## Footer (every screen)
(c) 2026 Community Connect. All Rights Reserved.
Developed by Tanuja (2401010100) & Yashi Agarwal (2401010109)
(The app uses the real copyright symbol.)
