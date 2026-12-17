-- SQL Server / order_db. Chạy một lần hoặc chạy lại an toàn.
-- Chỉ mở rộng schema, không gán khách/địa chỉ giả cho đơn cũ và không đổi snapshot cũ.
USE order_db;
GO
IF COL_LENGTH('dbo.orders', 'customer_id') IS NULL
    ALTER TABLE dbo.orders ADD customer_id BIGINT NULL;
IF COL_LENGTH('dbo.orders', 'address_id') IS NULL
    ALTER TABLE dbo.orders ADD address_id BIGINT NULL;
GO
ALTER TABLE dbo.orders ALTER COLUMN customer_name NVARCHAR(150) NOT NULL;
GO
-- Không có FK sang customer_db. ID liên service được kiểm tra qua RestClient.
