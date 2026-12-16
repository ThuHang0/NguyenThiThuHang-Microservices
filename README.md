# Hang Mobile – Lab 04–05

Sinh viên: Nguyễn Thị Thu Hằng. Đề tài: Website bán điện thoại online, phát triển tiếp từ Lab 02–03.

## Cấu trúc

| Thành phần | Công nghệ / dữ liệu | Cổng |
|---|---|---|
| `backend/product-service` | Spring Boot, MySQL `product_db`; sản phẩm và tồn kho | 8081 |
| `backend/order-service` | Spring Boot, SQL Server `order_db`; đơn hàng và chi tiết đơn | 8082 |
| `backend/customer-service` | Spring Boot, MySQL `customer_db`; khách hàng và địa chỉ | 8083 |
| `backend/inventory-service` | Spring Boot, MySQL `inventory_db`; API kho và giữ/trừ/hoàn hàng | 8084 |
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

Product và Order đã có từ Lab 04; Customer đã triển khai CRUD ở phần B. Inventory đã triển khai API kho ở phần B; việc bàn giao Consumer và dữ liệu từ Product thực hiện tiếp ở phần C. Sau bàn giao, Inventory là nguồn tồn kho duy nhất. Hai quy trình chốt là đặt hàng và hủy đơn, kết hợp RestClient với RabbitMQ.

Chi tiết: [kiến trúc, sơ đồ và kế hoạch chuyển đổi](docs/architecture.md). Báo cáo Word: [NguyenThiThuHang_MS_V2.docx](docs/NguyenThiThuHang_MS_V2.docx).

## Lab 05 – Customer Service (phần B, bước 1)

- Database riêng `customer_db`, port **8083**. DTO/Validation, lỗi tập trung, tìm kiếm tên/điện thoại/email, lọc trạng thái, phân trang; địa chỉ bắt buộc thuộc đúng khách.
- `DELETE` khách chuyển `active=false`, giữ mã và địa chỉ; `PUT` có thể kích hoạt lại. Khách ngừng hoạt động không được thêm/sửa địa chỉ. Xóa địa chỉ là xóa bản ghi; Order sẽ lưu snapshot khi tích hợp ở phần C.
- Chạy SQL [database/customer_db.sql](database/customer_db.sql) trong phpMyAdmin để tạo bảng và dữ liệu mẫu. Có thể chạy lại, không ghi đè khách hiện có. Service dùng Hibernate `update`; SQL mẫu chạy thủ công, không tự nạp mỗi lần khởi động.
- Sao chép `.env.example` → `.env` trong `backend/customer-service`, điền `CUSTOMER_MYSQL_*` (MySQL XAMPP mặc định `root`, mật khẩu trống); không commit `.env`.

```powershell
cd D:\LTW3\NguyenThiThuHang-Microservices\backend\customer-service
Copy-Item .env.example .env # chỉ lần đầu, nếu chưa có .env
.\mvnw.cmd spring-boot:run
```

Mở [danh sách khách](http://localhost:8083/api/customers). Customer chạy độc lập, chỉ cần MySQL; chưa nối Order/Frontend trong bước này.

| Method | URL dưới `http://localhost:8083` | Chức năng |
|---|---|---|
| GET | `/api/customers?q=Lab05&active=true&page=0&size=10` | Danh sách `content`, `page`, `size`, `totalElements`, `totalPages`; page từ 0, size 1–100 |
| POST / PUT | `/api/customers` / `/api/customers/{id}` | Thêm / cập nhật khách |
| GET / DELETE | `/api/customers/{id}` | Chi tiết / ngừng hoạt động |
| GET / POST | `/api/customers/{id}/addresses` | Danh sách / thêm địa chỉ |
| GET / PUT / DELETE | `/api/customers/{id}/addresses/{addressId}` | Chi tiết / cập nhật / xóa địa chỉ |

Body POST/PUT khách (Postman → Body → raw → JSON):

```json
{"fullName":"Nguyễn An","phone":"0901234567","email":"an@example.com","active":true}
```

Body POST/PUT địa chỉ (dùng `id` khách vừa tạo):

```json
{"recipientName":"Nguyễn An","phone":"0901234567","addressLine":"123 Đường A","ward":"Bến Thành","province":"TP. Hồ Chí Minh"}
```

HTTP: thêm `201`, đọc/sửa `200`, xóa `204`; sai dữ liệu `400`, không tìm thấy/sai chủ địa chỉ `404`, trùng điện thoại/email hoặc khách ngừng hoạt động `409`. Email không bắt buộc; điện thoại gồm 10 chữ số, bắt đầu bằng 0. GET khách vẫn trả khách ngừng hoạt động với `active=false` để Order kiểm tra khi tích hợp.

Kiểm thử: chạy `.\mvnw.cmd test` trong Customer Service (H2 độc lập, không sửa dữ liệu MySQL). Kiểm tra CRUD, trùng dữ liệu, chuẩn hóa, lọc/phân trang, quyền sở hữu địa chỉ, khách ngừng hoạt động, hai yêu cầu tạo trùng đồng thời và CORS.

## Lab 05 – Inventory Service (phần B, bước 2)

**Trạng thái:** đã có database/API Inventory ở **8084**; chưa chuyển Consumer, dữ liệu kho cũ hoặc luồng Order/Frontend. Bài đang chạy vẫn dùng kho ở Product. Không dùng hai bản tồn làm nguồn vận hành cùng lúc. Inventory bước này chưa khai báo Consumer/Queue nên không tranh message với Product; RabbitMQ và sự kiện kết quả làm ở bước bàn giao phần C.

- `onHand`: tồn thực tế; `reserved`: đang giữ; `available = onHand - reserved`. Database ràng buộc `0 <= reserved <= onHand`.
- CRUD kho, lọc `productIds` (tối đa 100 mã), `active`, `lowStock` (khả dụng <= 5) và phân trang từ 0, size 1–100.
- Khi thêm dòng kho, RestClient xác minh mã tại Product; không truy cập `product_db`. Timeout/lỗi Product trả 503; không tìm thấy 404; response thiếu/sai trường bắt buộc 502. Không sao chép số lượng từ Product tự động.
- Giữ nhiều sản phẩm trong một transaction, khóa theo mã tăng dần để chống bán vượt tồn; dùng mã đơn và snapshot chi tiết để chống lặp. Trùng mã đơn với nội dung khác trả 409.
- Trừ chỉ thực hiện với đơn đã giữ; giải phóng giữ không tăng tồn thực tế. Hoàn hàng đã trừ đúng một lần. Hủy đến trước lưu RELEASED để chặn giữ/trừ muộn. Dòng kho ngừng hoạt động không nhận giữ mới nhưng vẫn xử lý trừ/hoàn của đơn đã giữ.
- `PUT` sửa **tổng tồn thực tế**, không phải lượng cộng thêm; không được giảm dưới `reserved`. `DELETE` là ngừng hoạt động, giữ dữ liệu và lịch sử.

Chạy SQL [database/inventory_db.sql](database/inventory_db.sql) trong phpMyAdmin (có thể chạy lại; không xóa/ghi đè dữ liệu). Dữ liệu mẫu được tạo qua API trong [collection Postman](docs/InventoryService.postman_collection.json) để kiểm tra mã sản phẩm, không chèn mã sản phẩm giả bằng SQL.

```powershell
cd D:\LTW3\NguyenThiThuHang-Microservices\backend\inventory-service
# Chỉ lần đầu, nếu chưa có .env:
Copy-Item .env.example .env
.\mvnw.cmd spring-boot:run
```

MySQL XAMPP mặc định root/mật khẩu trống; có thể đổi `INVENTORY_MYSQL_*` và `PRODUCT_SERVICE_URL` trong `.env`. Product cần chạy khi thêm dòng kho. Đọc/sửa kho và xử lý giữ hàng dùng database Inventory, không cần RabbitMQ; khi nối Order, Order sẽ kiểm tra trạng thái sản phẩm/khách bằng RestClient trước khi gọi giữ hàng.

| Method | URL dưới `http://localhost:8084` | Chức năng |
|---|---|---|
| GET | `/api/stock-items?productIds=1,2&active=true&page=0&size=10` | Danh sách kho dạng `content`, thông tin phân trang |
| POST | `/api/stock-items` | Tạo dòng kho: `{"productId":1,"onHand":20,"active":true}` |
| GET / PUT / DELETE | `/api/stock-items/{productId}` | Xem / sửa (`{"onHand":20,"active":true}`) / ngừng hoạt động |
| POST | `/api/stock-reservations` | Giữ hàng, mới 201; gửi lại cùng nội dung 200 |
| GET | `/api/stock-reservations/{orderId}` | Tra cứu RESERVED / DEDUCTED / RELEASED |
| POST | `/api/stock-reservations/{orderId}/deduct` | Chuyển lượng đã giữ sang đã trừ |
| POST | `/api/stock-reservations/{orderId}/release` | Giải phóng/hoàn hoặc ghi dấu hủy đến trước |

Body giữ hàng (mã sản phẩm phải có dòng kho, `orderId` là mã đơn ổn định):

```json
{"orderId":900000001,"items":[{"productId":1,"quantity":2}]}
```

Body trừ/hoàn: chỉ `{"items":[{"productId":1,"quantity":2}]}`. Mỗi dòng 1–1000 chiếc, tối đa 100 dòng, không lặp productId. Đổi mã đơn cho lần thử nghiệp vụ mới; gửi lại cùng mã/nội dung để kiểm tra chống lặp. Không dùng mã đơn thật để thử thủ công. Lỗi dữ liệu 400, không tồn tại 404, thiếu hàng/sai trạng thái hoặc snapshot 409.

Kiểm thử tự động: `.\mvnw.cmd test` dùng H2 và Product giả lập cục bộ, không sửa MySQL thật. Đã kiểm chứng 14 test trên H2 và 14 test trên MariaDB XAMPP trong database kiểm thử riêng (đã dọn sau kiểm tra). Bộ test bao phủ CRUD, validation, lỗi/timeout Product, rollback nhiều dòng, gửi lặp/sai chi tiết, hủy trước, tràn số, nhiều đơn tranh kho, cùng mã đơn đồng thời và trừ/hủy đồng thời. Collection Postman dùng để bạn kiểm thử lại trên các service đang chạy.

**Bước tiếp theo:** tạm dừng đặt/hủy để đối chiếu và chuyển dữ liệu, chuyển Consumer từ Product sang Inventory, nối Order/Customer/Inventory rồi cập nhật Frontend. Bảng lịch sử đích dùng `status`; khi chuyển cần ánh xạ `cancelled=true` → RELEASED, `deducted=true && !cancelled` → DEDUCTED, giữ nguyên chi tiết. Bản cũ thiếu items phải bổ sung/đối chiếu qua API Order trước khi tiếp tục; không copy bảng cũ nguyên trạng hoặc xóa dấu xử lý.
