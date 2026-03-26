-- ═══════════════════════════════════════════════════════════════════════════
-- ATTENDANCE TRACKER - DATABASE SETUP
-- Limay Senior High School Information Hub v2.0
-- ═══════════════════════════════════════════════════════════════════════════

-- Create database
CREATE DATABASE IF NOT EXISTS attendance_db
CHARACTER SET utf8mb4
COLLATE utf8mb4_unicode_ci;

USE attendance_db;

-- ═══════════════════════════════════════════════════════════════════════════
-- TABLE 1: STUDENTS
-- Stores all student attendance records
-- ═══════════════════════════════════════════════════════════════════════════
CREATE TABLE IF NOT EXISTS students (
    auto_id        INT AUTO_INCREMENT PRIMARY KEY COMMENT 'Auto-incrementing primary key',
    id             VARCHAR(10)  NOT NULL UNIQUE COMMENT 'Student ID (business key)',
    name           VARCHAR(100) NOT NULL COMMENT 'Student full name',
    age            INT          NOT NULL COMMENT 'Student age',
    section        VARCHAR(50)  NOT NULL COMMENT 'Student section/class',
    time_of_day    VARCHAR(20)  NOT NULL COMMENT 'Time of submission (12-hour format)',
    date_time      VARCHAR(30)  NOT NULL COMMENT 'Full date and time of submission',
    status         VARCHAR(20)  NOT NULL COMMENT 'Attendance status (Present/Absent/Late)',
    submitted_by   VARCHAR(100) NOT NULL COMMENT 'Who submitted this record',
    date_submitted VARCHAR(50)  NOT NULL COMMENT 'Date when attendance was submitted',
    computer_id    VARCHAR(100) COMMENT 'Computer name and IP',
    created_at     TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT 'Record creation timestamp',
    updated_at     TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Last update timestamp',
    INDEX idx_date     (date_submitted) COMMENT 'Index for date queries',
    INDEX idx_section  (section) COMMENT 'Index for section queries',
    INDEX idx_status   (status) COMMENT 'Index for status queries',
    INDEX idx_computer (computer_id) COMMENT 'Index for computer tracking'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
COMMENT='Student attendance records';

-- ═══════════════════════════════════════════════════════════════════════════
-- TABLE 2: ACTIVITY LOG
-- Tracks all system activities for auditing
-- ═══════════════════════════════════════════════════════════════════════════
CREATE TABLE IF NOT EXISTS activity_log (
    log_id           INT AUTO_INCREMENT PRIMARY KEY COMMENT 'Log entry ID',
    computer_id      VARCHAR(100) NOT NULL COMMENT 'Computer identifier',
    activity_type    VARCHAR(50)  NOT NULL COMMENT 'Type of activity (LOGIN, LOGOUT, SUBMISSION, etc.)',
    activity_details TEXT COMMENT 'Detailed description of the activity',
    user_name        VARCHAR(100) COMMENT 'User who performed the activity',
    timestamp        DATETIME     NOT NULL COMMENT 'When the activity occurred',
    INDEX idx_timestamp (timestamp) COMMENT 'Index for time-based queries',
    INDEX idx_computer  (computer_id) COMMENT 'Index for computer-based queries',
    INDEX idx_activity  (activity_type) COMMENT 'Index for activity type queries',
    INDEX idx_user      (user_name) COMMENT 'Index for user-based queries'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
COMMENT='System activity audit log';

-- ═══════════════════════════════════════════════════════════════════════════
-- TABLE 3: CONNECTION STATUS
-- Monitors computer connections and status
-- ═══════════════════════════════════════════════════════════════════════════
CREATE TABLE IF NOT EXISTS connection_status (
    computer_id   VARCHAR(100) PRIMARY KEY COMMENT 'Unique computer identifier',
    computer_name VARCHAR(100) COMMENT 'Computer hostname',
    last_seen     DATETIME     NOT NULL COMMENT 'Last connection timestamp',
    status        VARCHAR(20)  NOT NULL COMMENT 'Connection status (ONLINE/OFFLINE)',
    `current_user`  VARCHAR(100) COMMENT 'Currently logged in user',
    INDEX idx_last_seen (last_seen) COMMENT 'Index for time-based queries',
    INDEX idx_status    (status) COMMENT 'Index for status queries'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
COMMENT='Computer connection tracking';

-- ═══════════════════════════════════════════════════════════════════════════
-- SAMPLE DATA (Optional - Remove if not needed)
-- ═══════════════════════════════════════════════════════════════════════════

-- Insert sample students
INSERT INTO students (id, name, age, section, time_of_day, date_time, status, submitted_by, date_submitted, computer_id)
VALUES
('1000', 'Juan Dela Cruz', 16, 'Grade 11-A', '08:30 AM', '2026-02-06 08:30:00', 'Present', 'Student', '06 February 2026', 'LAB-PC-01 (192.168.1.10)'),
('1001', 'Maria Santos', 17, 'Grade 12-B', '08:35 AM', '2026-02-06 08:35:00', 'Present', 'Student', '06 February 2026', 'LAB-PC-02 (192.168.1.11)'),
('1002', 'Pedro Reyes', 16, 'Grade 11-A', '08:40 AM', '2026-02-06 08:40:00', 'Present', 'Student', '06 February 2026', 'LAB-PC-03 (192.168.1.12)');

-- Insert sample activity logs
INSERT INTO activity_log (computer_id, activity_type, activity_details, user_name, timestamp)
VALUES
('LAB-PC-01 (192.168.1.10)', 'CONNECTION', 'Database connected successfully', 'SYSTEM', NOW()),
('LAB-PC-01 (192.168.1.10)', 'LOGIN', 'Admin logged in: Prof. Maria Santos', 'Prof. Maria Santos', NOW()),
('LAB-PC-02 (192.168.1.11)', 'SUBMISSION', 'Student Juan Dela Cruz (ID: 1000) submitted', 'Student', NOW());

-- Insert sample connection status
INSERT INTO connection_status (computer_id, computer_name, last_seen, status, `current_user`)
VALUES
('LAB-PC-01 (192.168.1.10)', 'LAB-PC-01', NOW(), 'ONLINE', 'Prof. Maria Santos'),
('LAB-PC-02 (192.168.1.11)', 'LAB-PC-02', NOW(), 'ONLINE', 'SYSTEM'),
('LAB-PC-03 (192.168.1.12)', 'LAB-PC-03', NOW(), 'ONLINE', 'SYSTEM');

-- ═══════════════════════════════════════════════════════════════════════════
-- USEFUL QUERIES
-- ═══════════════════════════════════════════════════════════════════════════

-- View all students
-- SELECT * FROM students ORDER BY auto_id DESC;

-- View today's attendance
-- SELECT * FROM students WHERE date_submitted = DATE_FORMAT(NOW(), '%d %M %Y') ORDER BY auto_id;

-- View recent activity
-- SELECT * FROM activity_log ORDER BY timestamp DESC LIMIT 20;

-- View online computers
-- SELECT * FROM connection_status WHERE status = 'ONLINE';

-- Count attendance by status
-- SELECT status, COUNT(*) as count FROM students GROUP BY status;

-- Count attendance by section
-- SELECT section, COUNT(*) as count FROM students GROUP BY section ORDER BY count DESC;

-- View attendance by date range
-- SELECT * FROM students WHERE STR_TO_DATE(date_submitted, '%d %M %Y') BETWEEN '2026-02-01' AND '2026-02-07';

-- ═══════════════════════════════════════════════════════════════════════════
-- MAINTENANCE QUERIES
-- ═══════════════════════════════════════════════════════════════════════════

-- Clear old activity logs (older than 30 days)
-- DELETE FROM activity_log WHERE timestamp < DATE_SUB(NOW(), INTERVAL 30 DAY);

-- Update offline computers (not seen in 5 minutes)
-- UPDATE connection_status SET status = 'OFFLINE' WHERE last_seen < DATE_SUB(NOW(), INTERVAL 5 MINUTE);

-- ═══════════════════════════════════════════════════════════════════════════
-- DATABASE SETUP COMPLETE
-- ═══════════════════════════════════════════════════════════════════════════

SELECT 'Database setup completed successfully!' AS Status;
SELECT 'You can now run the Java application.' AS NextStep;