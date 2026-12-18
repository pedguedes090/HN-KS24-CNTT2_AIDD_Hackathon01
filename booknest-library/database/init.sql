-- Reset the whole database (also removes tables you created yourself), then reload sample data.
-- Stop the backend before running this file, start it again afterwards.
DROP DATABASE IF EXISTS booknest_db;
CREATE DATABASE booknest_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE booknest_db;

CREATE TABLE books (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(150) NOT NULL,
  author VARCHAR(100) NOT NULL,
  price INT NOT NULL,
  daily_fine INT NOT NULL
);

CREATE TABLE members (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  full_name VARCHAR(100) NOT NULL,
  points INT NOT NULL DEFAULT 0
);

CREATE TABLE loans (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  book_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  borrow_date DATE NOT NULL,
  due_date DATE NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'RESERVED',
  renewal_count INT NOT NULL DEFAULT 0,
  renewed_days INT NOT NULL DEFAULT 0,
  renewal_fine INT NOT NULL DEFAULT 0,
  late_fine INT NOT NULL DEFAULT 0,
  damage_fee INT NOT NULL DEFAULT 0,
  points_change INT NOT NULL DEFAULT 0,
  return_condition VARCHAR(20) NULL,
  returned_date DATE NULL,
  CONSTRAINT fk_loans_book FOREIGN KEY (book_id) REFERENCES books(id),
  CONSTRAINT fk_loans_member FOREIGN KEY (member_id) REFERENCES members(id)
);

-- Renewal history designed for section 4.2
CREATE TABLE renewal_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  loan_id BIGINT NOT NULL,
  old_due_date DATE NOT NULL,
  new_due_date DATE NOT NULL,
  extra_days INT NOT NULL,
  fine INT NOT NULL,
  created_at DATE NOT NULL,
  CONSTRAINT fk_renewal_logs_loan FOREIGN KEY (loan_id) REFERENCES loans(id)
);

-- Default system date (BOOKNEST_TODAY): 2026-12-22

INSERT INTO books (id, title, author, price, daily_fine) VALUES
  (1, 'The Alchemist', 'Paulo Coelho', 79000, 3000),
  (2, 'How to Win Friends and Influence People', 'Dale Carnegie', 86000, 3000),
  (3, 'Harry Potter and the Chamber of Secrets', 'J.K. Rowling', 150000, 5000),
  (4, 'Sapiens: A Brief History of Humankind', 'Yuval Noah Harari', 240000, 8000),
  (5, 'Clean Code', 'Robert C. Martin', 320000, 10000),
  (6, 'The Little Prince', 'Antoine de Saint-Exupery', 45000, 3000),
  (7, 'Harry Potter and the Prisoner of Azkaban', 'J.K. Rowling', 160000, 5000);

INSERT INTO members (id, full_name, points) VALUES
  (1, 'Nguyen Thu Trang', 40),
  (2, 'Le Minh Khoa', 15),
  (3, 'Pham Bao Ngoc', 5),
  (4, 'Tran Duc Huy', 25),
  (5, 'Vo Thanh Tam', 8);

INSERT INTO loans (id, book_id, member_id, borrow_date, due_date, status, renewal_count, renewed_days, renewal_fine, late_fine, damage_fee, points_change, return_condition, returned_date) VALUES
  ( 1, 3, 1, '2026-12-22', '2027-01-05', 'RESERVED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 2, 5, 2, '2026-12-24', '2027-01-07', 'RESERVED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 3, 1, 3, '2026-12-18', '2027-01-01', 'RESERVED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 4, 4, 4, '2026-12-20', '2027-01-03', 'RESERVED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 5, 2, 1, '2026-12-10', '2026-12-24', 'BORROWED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 6, 7, 2, '2026-12-05', '2026-12-19', 'BORROWED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 7, 6, 5, '2026-12-01', '2026-12-15', 'BORROWED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 8, 1, 4, '2026-11-16', '2026-11-30', 'BORROWED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  ( 9, 5, 3, '2026-12-08', '2026-12-29', 'BORROWED', 2, 7, 0, 0, 0, 0, NULL, NULL),
  (10, 3, 3, '2026-12-12', '2026-12-26', 'BORROWED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  (11, 4, 5, '2026-12-14', '2026-12-28', 'BORROWED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  (12, 2, 2, '2026-12-15', '2026-12-29', 'CANCELLED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  (13, 3, 1, '2026-11-20', '2026-12-04', 'RETURNED', 0, 0, 0, 0, 0, 10, 'GOOD', '2026-11-30'),
  (14, 7, 4, '2026-11-25', '2026-12-09', 'RETURNED', 0, 0, 0, 10000, 0, 0, 'GOOD', '2026-12-11'),
  (15, 5, 2, '2026-11-24', '2026-12-12', 'RETURNED', 1, 4, 0, 70000, 0, -10, 'GOOD', '2026-12-17'),
  (16, 1, 1, '2026-11-28', '2026-12-12', 'RETURNED', 0, 0, 0, 0, 0, 10, 'GOOD', '2026-12-12'),
  (17, 4, 3, '2026-11-10', '2026-12-03', 'RETURNED', 1, 7, 16000, 40000, 0, -10, 'GOOD', '2026-12-07'),
  (18, 2, 4, '2026-12-02', '2026-12-16', 'CANCELLED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  (19, 6, 1, '2026-12-27', '2027-01-10', 'RESERVED', 0, 0, 0, 0, 0, 0, NULL, NULL),
  (20, 7, 5, '2026-12-08', '2026-12-22', 'BORROWED', 0, 0, 0, 0, 0, 0, NULL, NULL);
