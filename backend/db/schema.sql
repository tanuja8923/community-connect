-- Community Connect schema (MySQL 8 / MariaDB 10.6+)
CREATE TABLE branches (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  active BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

CREATE TABLE users (
  id INT AUTO_INCREMENT PRIMARY KEY,
  role ENUM('STUDENT','FACULTY','ADMIN') NOT NULL,
  name VARCHAR(120) NOT NULL,
  email VARCHAR(190) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  email_verified BOOLEAN NOT NULL DEFAULT FALSE,
  status ENUM('PENDING','ACTIVE','BLOCKED') NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE student_profiles (
  user_id INT PRIMARY KEY,
  roll_no VARCHAR(30) NOT NULL UNIQUE,
  branch_id INT NOT NULL,
  batch_year SMALLINT NOT NULL,
  semester TINYINT NOT NULL CHECK (semester BETWEEN 1 AND 12),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (branch_id) REFERENCES branches(id)
) ENGINE=InnoDB;

CREATE TABLE faculty_profiles (
  user_id INT PRIMARY KEY,
  employee_id VARCHAR(30) NOT NULL UNIQUE,
  branch_id INT NOT NULL,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (branch_id) REFERENCES branches(id)
) ENGINE=InnoDB;

CREATE TABLE email_otps (
  user_id INT PRIMARY KEY,
  otp_hash VARCHAR(100) NOT NULL,
  expires_at DATETIME NOT NULL,
  attempts TINYINT NOT NULL DEFAULT 0,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE categories (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(80) NOT NULL UNIQUE,
  active BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

CREATE TABLE programs (
  id INT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(150) NOT NULL,
  description TEXT NOT NULL,
  faculty_id INT NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  status ENUM('DRAFT','OPEN','CLOSED') NOT NULL DEFAULT 'OPEN',
  CHECK (end_date >= start_date),
  FOREIGN KEY (faculty_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE program_participants (
  program_id INT NOT NULL,
  student_id INT NOT NULL,
  joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (program_id, student_id),
  FOREIGN KEY (program_id) REFERENCES programs(id) ON DELETE CASCADE,
  FOREIGN KEY (student_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE activities (
  id INT AUTO_INCREMENT PRIMARY KEY,
  student_id INT NOT NULL,
  program_id INT NOT NULL,
  category_id INT NULL,
  custom_category VARCHAR(80) NULL,
  title VARCHAR(150) NOT NULL,
  description TEXT NOT NULL,
  activity_date DATE NOT NULL,
  hours DECIMAL(4,1) NOT NULL CHECK (hours > 0 AND hours <= 24),
  status ENUM('PENDING','APPROVED','REJECTED') NOT NULL DEFAULT 'PENDING',
  feedback TEXT NULL,
  reviewed_by INT NULL,
  reviewed_at DATETIME NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CHECK ((category_id IS NULL) <> (custom_category IS NULL)),
  CHECK (status <> 'REJECTED' OR CHAR_LENGTH(TRIM(COALESCE(feedback,''))) > 0),
  FOREIGN KEY (program_id, student_id) REFERENCES program_participants(program_id, student_id),
  FOREIGN KEY (category_id) REFERENCES categories(id),
  FOREIGN KEY (reviewed_by) REFERENCES users(id),
  INDEX (student_id, status), INDEX (program_id, status)
) ENGINE=InnoDB;

CREATE TABLE activity_files (
  id INT AUTO_INCREMENT PRIMARY KEY,
  activity_id INT NOT NULL,
  kind ENUM('PHOTO','REPORT') NOT NULL,
  source ENUM('CAMERA','UPLOAD') NOT NULL,
  stored_name VARCHAR(100) NOT NULL UNIQUE,
  original_name VARCHAR(255) NOT NULL,
  mime_type VARCHAR(100) NOT NULL,
  latitude DECIMAL(9,6) NULL,
  longitude DECIMAL(9,6) NULL,
  accuracy_m FLOAT NULL,
  captured_at DATETIME NULL,
  FOREIGN KEY (activity_id) REFERENCES activities(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE notifications (
  id INT AUTO_INCREMENT PRIMARY KEY,
  user_id INT NOT NULL,
  message VARCHAR(255) NOT NULL,
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE achievements (
  id INT AUTO_INCREMENT PRIMARY KEY,
  student_id INT NOT NULL,
  title VARCHAR(150) NOT NULL,
  awarded_on DATE NOT NULL,
  FOREIGN KEY (student_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

INSERT INTO branches (name) VALUES ('CSE'),('CSE (AIML)'),('CSE (DS)'),('IT'),('ECE'),('EOC');
INSERT INTO categories (name) VALUES ('Education'),('Environment'),('Health'),('Cleanliness'),('Social Welfare');
