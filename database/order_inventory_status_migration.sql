-- SQL Server / order_db. Bổ sung cột, giữ nguyên lịch sử và snapshot cũ.
USE order_db;
GO
IF COL_LENGTH('dbo.orders', 'inventory_status') IS NULL
    ALTER TABLE dbo.orders ADD inventory_status VARCHAR(30) NOT NULL
        CONSTRAINT DF_orders_inventory_status DEFAULT 'UNKNOWN' WITH VALUES;
IF COL_LENGTH('dbo.orders', 'inventory_error') IS NULL
    ALTER TABLE dbo.orders ADD inventory_error NVARCHAR(300) NULL;
IF COL_LENGTH('dbo.orders', 'inventory_updated_at') IS NULL
    ALTER TABLE dbo.orders ADD inventory_updated_at DATETIME2 NULL;
GO
-- UNKNOWN: đơn lịch sử chưa có kết quả kho; không tự suy đoán đã trừ/hoàn.
-- Không có khóa ngoại sang inventory_db.
