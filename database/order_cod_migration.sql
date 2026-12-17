-- SQL Server / order_db. Bổ sung cột an toàn, không suy đoán thanh toán của đơn cũ.
USE order_db;
GO
IF COL_LENGTH('dbo.orders', 'payment_method') IS NULL
    ALTER TABLE dbo.orders ADD payment_method VARCHAR(20) NOT NULL
        CONSTRAINT DF_orders_payment_method DEFAULT 'UNKNOWN' WITH VALUES;
IF COL_LENGTH('dbo.orders', 'payment_status') IS NULL
    ALTER TABLE dbo.orders ADD payment_status VARCHAR(20) NOT NULL
        CONSTRAINT DF_orders_payment_status DEFAULT 'UNKNOWN' WITH VALUES;
IF COL_LENGTH('dbo.orders', 'paid_amount') IS NULL
    ALTER TABLE dbo.orders ADD paid_amount DECIMAL(15,2) NULL;
IF COL_LENGTH('dbo.orders', 'paid_at') IS NULL
    ALTER TABLE dbo.orders ADD paid_at DATETIME2(6) NULL;
IF COL_LENGTH('dbo.orders', 'completed_at') IS NULL
    ALTER TABLE dbo.orders ADD completed_at DATETIME2(6) NULL;
GO
-- Đơn mới được ứng dụng gán COD / UNPAID / paid_amount=0.
-- Đơn lịch sử giữ UNKNOWN và thời điểm NULL, cần đối soát riêng trước khi xử lý thanh toán.
