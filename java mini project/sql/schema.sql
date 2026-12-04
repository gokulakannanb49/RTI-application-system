-- ============================================================
-- RTI Application Tracking System - MySQL Schema & Sample Data
-- ============================================================

CREATE DATABASE IF NOT EXISTS rti_tracking_db;
USE rti_tracking_db;

-- Drop tables in reverse dependency order for clean re-runs
DROP TABLE IF EXISTS response;
DROP TABLE IF EXISTS query;
DROP TABLE IF EXISTS department;
DROP TABLE IF EXISTS applicant;

-- 1. Applicant Table
CREATE TABLE applicant (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(120) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL,
    address VARCHAR(255) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 2. Department Table
CREATE TABLE department (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    officer_name VARCHAR(100) NOT NULL
);

-- 3. RTI Query Table
CREATE TABLE query (
    id INT AUTO_INCREMENT PRIMARY KEY,
    applicant_id INT NOT NULL,
    department_id INT NOT NULL,
    subject VARCHAR(150) NOT NULL,
    description TEXT NOT NULL,
    date_filed DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status ENUM('PENDING', 'IN_PROGRESS', 'RESPONDED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
    CONSTRAINT fk_query_applicant
        FOREIGN KEY (applicant_id) REFERENCES applicant(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_query_department
        FOREIGN KEY (department_id) REFERENCES department(id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

-- 4. Response Table
CREATE TABLE response (
    response_id INT AUTO_INCREMENT PRIMARY KEY,
    query_id INT NOT NULL UNIQUE,
    response_text TEXT NOT NULL,
    response_date DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_response_query
        FOREIGN KEY (query_id) REFERENCES query(id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

-- ============================================================
-- Sample Seed Data
-- ============================================================

INSERT INTO applicant (name, email, phone, address) VALUES
('Aarav Sharma', 'aarav.sharma@example.com', '9876543210', '12 MG Road, Bengaluru'),
('Priya Nair', 'priya.nair@example.com', '9123456780', '45 Anna Salai, Chennai'),
('Rohan Verma', 'rohan.verma@example.com', '9988776655', '78 Park Street, Kolkata');

INSERT INTO department (name, officer_name) VALUES
('Public Works Department', 'Mr. Rajesh Kumar'),
('Education Department', 'Ms. Anita Desai'),
('Municipal Corporation', 'Mr. Vikram Singh');

-- Sample Queries (Notice varying date_filed so FIFO queue order can be tested)
INSERT INTO query (applicant_id, department_id, subject, description, date_filed, status) VALUES
(1, 1, 'Road Repair Budget 2025', 'Requesting itemized expenditure for Ward 14 road resurfacing.', '2026-01-10 09:30:00', 'PENDING'),
(2, 1, 'Streetlight Installation Status', 'Seeking timeline and contractor details for Sector 5 streetlights.', '2026-01-12 11:15:00', 'PENDING'),
(3, 2, 'Scholarship Disbursement Delay', 'Requesting reason for delay in post-matric scholarship release.', '2026-01-14 14:20:00', 'PENDING'),
(1, 2, 'School Mid-Day Meal Audit', 'Copy of quarterly inspection report for Government High School.', '2026-01-08 10:00:00', 'RESPONDED'),
(2, 3, 'Water Supply Schedule', 'Requesting official water supply timings for Zone B.', '2026-01-11 16:45:00', 'IN_PROGRESS');

-- Sample Response for query #4 (RESPONDED)
INSERT INTO response (query_id, response_text, response_date) VALUES
(4, 'The quarterly mid-day meal inspection was completed on 05-Jan-2026. All hygiene and nutrition standards were met. Summary report attached at district office.', '2026-01-15 10:30:00');
