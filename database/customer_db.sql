-- Lab05: Customer Service. Chạy thủ công trong phpMyAdmin (tab SQL) hoặc MySQL CLI.
-- Dữ liệu minh họa; không có mật khẩu và không sửa dữ liệu khách đã tồn tại.
CREATE DATABASE IF NOT EXISTS customer_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE customer_db;

CREATE TABLE IF NOT EXISTS customers (
    id BIGINT NOT NULL AUTO_INCREMENT,
    full_name VARCHAR(150) NOT NULL,
    phone VARCHAR(10) NOT NULL,
    email VARCHAR(254) NULL,
    active BIT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_customers_phone UNIQUE (phone),
    CONSTRAINT uk_customers_email UNIQUE (email)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS customer_addresses (
    id BIGINT NOT NULL AUTO_INCREMENT,
    customer_id BIGINT NOT NULL,
    recipient_name VARCHAR(150) NOT NULL,
    phone VARCHAR(10) NOT NULL,
    address_line VARCHAR(255) NOT NULL,
    ward VARCHAR(100) NOT NULL,
    province VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_customer_addresses_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
) ENGINE=InnoDB;

START TRANSACTION;
INSERT INTO customers (full_name, phone, email, active)
SELECT 'Khách mẫu Lab05', '0900000001', 'khach.lab05@example.com', b'1'
WHERE NOT EXISTS (SELECT 1 FROM customers WHERE phone = '0900000001' OR email = 'khach.lab05@example.com');
INSERT INTO customers (full_name, phone, email, active)
SELECT 'Khách ngừng hoạt động Lab05', '0900000002', NULL, b'0'
WHERE NOT EXISTS (SELECT 1 FROM customers WHERE phone = '0900000002');
INSERT INTO customer_addresses (customer_id, recipient_name, phone, address_line, ward, province)
SELECT c.id, 'Khách mẫu Lab05', '0900000001', '123 Đường mẫu', 'Bến Thành', 'TP. Hồ Chí Minh'
FROM customers c
WHERE c.phone = '0900000001' AND NOT EXISTS (
    SELECT 1 FROM customer_addresses a WHERE a.customer_id = c.id AND a.address_line = '123 Đường mẫu'
);
COMMIT;
