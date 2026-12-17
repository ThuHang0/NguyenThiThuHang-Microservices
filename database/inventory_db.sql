-- Lab05 - Inventory Service. Chạy thủ công; không truy cập database service khác.
-- Chỉ tạo cấu trúc, không ghi đè tồn kho hoặc lịch sử đang có.
CREATE DATABASE IF NOT EXISTS inventory_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE inventory_db;

CREATE TABLE IF NOT EXISTS stock_items (
    product_id BIGINT NOT NULL,
    on_hand INT NOT NULL,
    reserved INT NOT NULL DEFAULT 0,
    active BIT NOT NULL,
    PRIMARY KEY (product_id),
    CONSTRAINT chk_inventory_balances CHECK (on_hand >= 0 AND reserved >= 0 AND reserved <= on_hand)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS processed_stock_orders (
    order_id BIGINT NOT NULL,
    status ENUM('RESERVED', 'DEDUCTED', 'RELEASED') NOT NULL,
    processed_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (order_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS processed_stock_order_items (
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    PRIMARY KEY (order_id, product_id),
    CONSTRAINT fk_stock_order_items_order FOREIGN KEY (order_id) REFERENCES processed_stock_orders(order_id),
    CONSTRAINT chk_inventory_order_quantity CHECK (quantity > 0 AND quantity <= 1000)
) ENGINE=InnoDB;

-- Dữ liệu mẫu tạo qua POST /api/stock-items sau khi Product Service hoạt động,
-- để Inventory kiểm tra productId bằng RestClient. Xem collection Postman và README.
-- KHÔNG copy trực tiếp các bảng processed_stock_* từ Product: schema đích dùng status.
-- Bàn giao sau: deducted/cancelled của bản cũ cần ánh xạ DEDUCTED/RELEASED,
-- giữ nguyên order_id, toàn bộ items và mốc xử lý; đối chiếu khi dừng đặt/hủy.

-- Consumer chỉ khởi động khi snapshot chuyển kho đã được xác minh trong cùng transaction.
CREATE TABLE IF NOT EXISTS inventory_migrations (
    migration_key VARCHAR(80) NOT NULL PRIMARY KEY,
    snapshot_sha256 CHAR(64) NOT NULL,
    stock_count INT NOT NULL,
    total_on_hand BIGINT NOT NULL,
    order_count INT NOT NULL,
    item_count INT NOT NULL,
    migrated_at DATETIME(6) NOT NULL,
    verified BIT NOT NULL,
    CONSTRAINT chk_inventory_migration_verified CHECK (verified = 1)
) ENGINE=InnoDB;
