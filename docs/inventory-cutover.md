# Bàn giao kho Product → Inventory – Lab05

## Đã thực hiện trên máy hiện tại

- Đã chuyển **1 sản phẩm, tổng tồn thực tế 20**, `reserved=0`. Nguồn Product chưa có lịch sử xử lý nên số bản ghi lịch sử cần nhập là 0; không tự suy diễn các đơn cũ đã trừ kho.
- Snapshot nguồn và đối chiếu được lưu tại `tmp/inventory-cutover-20261216-235420-681095/`. Thư mục tmp bị Git bỏ qua. Không xuất tên, số điện thoại hoặc địa chỉ khách vào snapshot kho.
- Dấu `product-stock-v1` trong `inventory_migrations` được ghi cùng transaction nhập dữ liệu và kiểm tra số dòng, tổng tồn, số bản ghi/chi tiết lịch sử. Chạy lại công cụ sẽ không reset tồn đang vận hành.
- Product giữ nguyên dữ liệu nguồn, nhưng đã gỡ Consumer, dependency RabbitMQ và code cập nhật số lượng. JAR Product không còn các lớp xử lý kho cũ. API catalog trả `quantity=null`; frontend lấy tồn từ Inventory.
- Inventory tiếp nhận hai queue/routing key hiện có. Không purge hoặc lấy message ra khỏi queue trong thao tác chuyển dữ liệu.

## Quy trình cho máy chưa chuyển dữ liệu

Cần Python 3 và MySQL CLI (XAMPP mặc định `C:/xampp/mysql/bin/mysql.exe`). Công cụ đọc cấu hình `.env` của Product/Inventory, không in mật khẩu; nguồn/đích lần lượt phải là `product_db`/`inventory_db`.

1. Tạm dừng đặt/hủy và chỉnh số lượng. Dừng Order, Product và Inventory; hoặc chạy Product/Order ở chế độ chỉ đọc bằng `--app.maintenance=true`. Inventory phải dừng hẳn.
2. Xác nhận Consumer cũ đã dừng. Công cụ tự kiểm tra Consumer/message chưa ACK qua RabbitMQ Management; có message đang chờ vẫn được giữ nguyên để xử lý sau.
3. Từ thư mục gốc chạy:

```powershell
python database/migrate_inventory.py
```

Có thể chỉ định `--mysql` nếu vị trí mysql.exe khác. Nếu lịch sử cũ thiếu chi tiết, cần chạy Order ở chế độ bảo trì để công cụ đọc GET `/api/orders/{id}`; chỉ trích ID và số lượng, không lưu thông tin khách. Ví dụ từ thư mục Order:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--app.maintenance=true"
```

Công cụ sẽ dừng nếu nguồn thay đổi, đích đã có dữ liệu nhưng chưa được xác minh, Consumer cũ còn chạy hoặc trạng thái lịch sử không rõ. Không tự xóa dữ liệu đích. Các bản ghi cũ được ánh xạ: `cancelled=true` → RELEASED; `deducted=true && !cancelled` → DEDUCTED; giữ nguyên orderId, productId, quantity và mốc xử lý. Không copy nguyên schema cũ.

4. Đối chiếu `verification.json` trong thư mục snapshot. Chỉ sau transaction thành công mới bật Inventory, rồi Product/Order bình thường. Consumer Inventory mặc định bật nhưng từ chối khởi động nếu chưa có dấu bàn giao hợp lệ.
5. Trong RabbitMQ Management, mỗi queue kho phải có đúng một Consumer Inventory. Khi kiểm tra tạm ngừng Consumer, có thể chạy Inventory với `--app.stock.consumer.enabled=false`; bật lại bằng cách khởi động bình thường.

## Kiểm chứng

Kết quả chốt: 37 test backend đạt (Product 2, Order 16, Inventory 19), 4 test migration đạt và frontend build thành công.

- Unit/API: Product catalog; Order giữ hàng trước khi phát message, rollback giải phóng, lỗi Inventory không lưu đơn, hủy không commit khi không tra cứu được kho; Inventory giữ/trừ/hoàn, cạnh tranh, chống lặp, tương thích message cũ và khóa khởi động Consumer.
- Migration: giữ số lượng/ID/chi tiết/trạng thái; không ghi đè đích có dữ liệu; không nhập lại khi đã chuyển; nguồn đổi sau snapshot phải dừng.
- Đã thử bằng Order H2 tạm ở port 18082 và mã đơn riêng `900000000001`–`900000000003`; không thêm đơn vào SQL Server thật. Tạo đơn 2 chiếc: tồn 20 → 18; hủy và gửi lặp trừ/hoàn: tồn về 20, không tăng/giảm thêm.
- Khi Consumer tắt, đơn 3 chiếc được giữ: onHand=20, reserved=3, available=17; đơn đòi 18 bị từ chối 409. Message trừ và hoàn chờ ở hai queue, không có Consumer nhận. Khi bật lại, lượng giữ được giải phóng, tồn trở về 20. Hai queue đã rỗng, mỗi queue chỉ có một Consumer Inventory. Đã dọn đúng ba bản ghi thử và dừng các phiên kiểm thử do công cụ mở; tồn thực tế vẫn 20, reserved=0.
- Frontend service đã kiểm tra dùng `available` từ Inventory, giữ riêng `onHand` để chỉnh tồn, không ghi đè tồn khi chỉ sửa giá/tên và không dùng tồn Product khi Inventory mất kết nối. Thêm catalog nhưng ghi kho lỗi sẽ giữ mã sản phẩm để thử lại mà không tạo trùng SKU.

## Khi có sự cố

Dừng luồng ghi và các Consumer trước khi đối soát. Giữ snapshot, bảng lịch sử, message đang chờ và log. Không bật lại Consumer Product cùng Inventory. Không đổ snapshot Product cũ lên Inventory sau khi đã nhận giao dịch mới; nguồn Product chỉ là mốc đối chiếu ban đầu. Sửa tiếp trên trạng thái Inventory đang có và đối soát theo mã đơn.

Outbox, tự phát lại khi broker lỗi, sự kiện kết quả kho và tích hợp Customer vào đơn chưa thuộc bước này. Nếu việc giải phóng sau rollback không kết nối được Inventory, log chỉ rõ mã đơn cần đối soát, không ghi thông tin nhạy cảm.
