# Hang Mobile – Lab 04

Sinh viên: Nguyễn Thị Thu Hằng. Đề tài: Website bán điện thoại online, phát triển tiếp từ Lab 02–03.

## Cấu trúc

| Thành phần | Công nghệ / dữ liệu | Cổng |
|---|---|---|
| `backend/product-service` | Spring Boot, MySQL `product_db`; sản phẩm và tồn kho | 8081 |
| `backend/order-service` | Spring Boot, SQL Server `order_db`; đơn hàng và chi tiết đơn | 8082 |
| `frontend` | ReactJS, Vite, Axios; Client và Admin | 5173 |
| RabbitMQ | Cài trực tiếp trên Windows cùng Erlang/OTP | 5672; quản trị 15672 |

## Nội dung Lab 04

- So sánh xử lý đồng bộ với `@Async`; thực hành message String rồi chuyển sang JSON bằng DTO và Message Converter. Các giai đoạn được lưu trong lịch sử Git.
- Kết hợp RestClient và RabbitMQ: Order Service lấy thông tin, giá từ Product Service, lưu đơn rồi phát message sau khi transaction commit.
- Product Service nhận message để trừ kho; khi hủy đơn PENDING/CONFIRMED, nhận message hoàn kho. Có kiểm tra dữ liệu, transaction và chống xử lý lặp, kể cả hủy đến trước message trừ kho.
- Client hiển thị ảnh thật, giỏ hàng và đặt hàng; Admin quản lý danh mục, thương hiệu, sản phẩm, ảnh và trạng thái đơn.

## Luồng RabbitMQ

Producer nghiệp vụ: **Order Service**. Consumer nghiệp vụ: **Product Service**. Exchange `hangmobile.stock.exchange` loại **Direct**; Binding nối từng Queue với Exchange theo Routing Key tương ứng.

| Nghiệp vụ | Queue | Routing Key | Message DTO | Kết quả |
|---|---|---|---|---|
| Trừ kho sau tạo đơn | `hangmobile.stock.queue` | `stock.deduct` | `StockDeductionMessage` | Giảm số lượng, ghi nhận đơn đã xử lý |
| Hoàn kho khi hủy đơn | `hangmobile.stock.restore.queue` | `stock.restore` | `StockRestorationMessage` | Hoàn lại hàng đã trừ hoặc chặn lần trừ đến sau |

Hai DTO truyền `orderId` và `items` gồm `productId`, `quantity`. Demo email dùng Default Exchange và `email.queue`, Producer/Consumer cùng nằm trong Order Service; chỉ mô phỏng, không gửi email thật hay tạo đơn trong database.

## Cấu hình và chạy

Yêu cầu: JDK 21, Node.js tương thích với Vite, MySQL, SQL Server, Erlang/OTP và RabbitMQ.

1. Bật MySQL, SQL Server và dịch vụ RabbitMQ. Tạo database `product_db`, `order_db` nếu chưa có.
2. Sao chép `.env.example` thành `.env` trong từng backend và `frontend`; điền kết nối database, API. Giữ cấu hình đang chạy được; không commit `.env` chứa mật khẩu.
3. RabbitMQ mặc định trong cả hai backend: `localhost:5672`, tài khoản local `guest/guest`. Bật plugin `rabbitmq_management` để mở [trang quản trị](http://localhost:15672).
4. Từ thư mục gốc, mở ba terminal riêng:

```powershell
# Terminal 1
cd backend/product-service
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 2
cd backend/order-service
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 3
cd frontend
npm install
npm run dev -- --port 5173 --strictPort
```

Giữ ba terminal đang chạy. Mở [Client](http://localhost:5173/products) hoặc [Admin](http://localhost:5173/admin).

## Kiểm thử

- Demo JSON: POST `http://localhost:8082/api/demo/order`, ví dụ `{"orderId":1,"to":"hang@example.com","subject":"Xác nhận đơn","content":"Nội dung kiểm tra"}`.
- Nghiệp vụ thật: POST `http://localhost:8082/api/orders` với thông tin khách và `items`; PATCH `/api/orders/{id}/status` với `{"status":"CANCELLED"}` để thử hoàn kho.
- Kiểm tra đủ các tình huống: Consumer hoạt động, tạm dừng, khôi phục; nhiều request đồng thời; message không hợp lệ. Kiểm tra thêm message lặp và tồn kho trước/sau đặt, hủy đơn.
- Tạm dừng Consumer bằng `spring.rabbitmq.listener.simple.auto-startup=false` trong Product Service rồi khởi động lại; Order Service vẫn chạy. Quan sát Ready, Unacked, Consumers trên RabbitMQ. Khôi phục thành `true`, khởi động lại để xử lý message chờ.
- Chạy `.\mvnw.cmd test` trong từng backend (H2, không dùng dữ liệu thật); chạy `npm run build` trong `frontend`.

Giới hạn hiện tại: chưa tự gửi lại message khi broker gặp sự cố; message sai nghiệp vụ được ghi log và từ chối, chưa có hàng đợi lỗi.

Commit và Push sau khi hoàn thành, kiểm tra từng giai đoạn hoặc chức năng.

## Lab 05 – Kiến trúc đã chốt (phần A)

Kiến trúc đích gồm 4 Business Microservices:

| Service | Port | Database |
|---|---|---|
| Product | 8081 | MySQL `product_db` |
| Order | 8082 | SQL Server `order_db` |
| Customer | 8083 | MySQL `customer_db` |
| Inventory | 8084 | MySQL `inventory_db` |

Hiện Product và Order đã chạy; Customer và Inventory là thiết kế cho phần B–C, chưa triển khai. Inventory sẽ là nguồn tồn kho duy nhất, tiếp nhận phần giữ/trừ/hoàn kho đang ở Product. Hai quy trình chốt là đặt hàng và hủy đơn, kết hợp RestClient với RabbitMQ.

Chi tiết: [kiến trúc, sơ đồ và kế hoạch chuyển đổi](docs/architecture.md). Báo cáo Word: [NguyenThiThuHang_MS_V2.docx](docs/NguyenThiThuHang_MS_V2.docx).
