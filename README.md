# Lab 02 – Quản lý bán điện thoại online

Sinh viên: Nguyễn Thị Thu Hằng.

## Cấu trúc theo đề

```text
NguyenThiThuHang-Microservices/
├── backend/
│   ├── product-service/
│   └── order-service/
├── frontend/
│   ├── admin/
│   └── client/
├── .gitignore
└── README.md
```

Mỗi service là một dự án Spring Boot độc lập. Code nghiệp vụ được tổ chức trong bốn package `entity`, `repository`, `service`, `controller`. Hai thư mục frontend được giữ theo sơ đồ đề bài, chưa xây dựng giao diện trong Lab 02.

## Hai microservice ưu tiên

| Service | Cổng | Hệ quản trị | Database | Bảng |
|---|---|---|---|---|
| Product Service | 8081 | MySQL | product_db | categories, brands, products, product_images |
| Order Service | 8082 | SQL Server | order_db | orders, order_items |

Quan hệ nội bộ: Category 1–N Product, Brand 1–N Product, Product 1–N ProductImage, Order 1–N OrderItem. Mỗi bảng có Entity và JpaRepository tương ứng. OrderItem lưu productId, tên và đơn giá; không có khóa ngoại sang database của Product Service. Dùng BigDecimal cho tiền tệ.

Lab 02 thực hiện database và REST API CRUD. Chưa thực hiện gọi giữa các service, giữ/trừ tồn kho hoặc thanh toán; các quy trình liên service triển khai từ Lab 03.

## Cấu hình và chạy

Yêu cầu JDK 21, MySQL, SQL Server. Dùng Maven Wrapper có sẵn trong từng service.

1. Tạo database rỗng `product_db` trong MySQL và `order_db` trong SQL Server. Hibernate tạo bảng khi khởi động theo `spring.jpa.hibernate.ddl-auto=update`.
2. Sao chép `.env.example` thành `.env` trong từng service, điền thông tin kết nối của bạn. Giữ `.env` Product Service hiện có nếu đã cấu hình đúng. Không đưa mật khẩu lên Git.
3. Mở hai terminal riêng:

```powershell
cd backend/product-service
.\mvnw.cmd spring-boot:run
```

```powershell
cd backend/order-service
.\mvnw.cmd spring-boot:run
```

Cần cấu hình `JAVA_HOME` trỏ tới JDK 21 nếu chưa có. SQL Server mặc định kết nối TCP cổng 1433. Nếu dùng SQLEXPRESS, sửa `SQLSERVER_URL` trong `.env` theo instance thực tế, ví dụ:

```properties
SQLSERVER_URL=jdbc:sqlserver://localhost;instanceName=SQLEXPRESS;databaseName=order_db;encrypt=true;trustServerCertificate=true
```

## Kiểm thử CRUD bằng Postman

| Resource | Base URL |
|---|---|
| categories | http://localhost:8081/api/categories |
| brands | http://localhost:8081/api/brands |
| products | http://localhost:8081/api/products |
| product-images | http://localhost:8081/api/product-images |
| orders | http://localhost:8082/api/orders |

Mỗi resource hỗ trợ GET danh sách, GET `/{id}`, POST, PUT `/{id}`, DELETE `/{id}`. POST/PUT gửi JSON với Content-Type: application/json. Chi tiết đơn được thêm/sửa/xóa qua mảng `items` của đơn, không cần Controller CRUD riêng theo lưu ý của đề.

Tạo danh mục và thương hiệu trước, ghi lại ID thực tế để tạo sản phẩm. Body danh mục/thương hiệu:

```json
{"name":"Điện thoại","description":"Điện thoại thông minh"}
```

Body sản phẩm (thay ID bằng dữ liệu đã tạo):

```json
{"name":"iPhone 16 128GB","sku":"IP16-128","price":19990000,"quantity":20,"active":true,"category":{"id":1},"brand":{"id":1},"specifications":"128GB, OLED","description":"Điện thoại mẫu"}
```

Body ảnh sản phẩm:

```json
{"product":{"id":1},"imageUrl":"https://example.com/phone.jpg","altText":"Ảnh điện thoại","sortOrder":0}
```

Body đơn hàng:

```json
{"customerName":"Nguyễn An","phone":"0901234567","address":"123 Nguyễn Trãi","status":"PENDING","items":[{"productId":1,"productName":"iPhone 16 128GB","unitPrice":19990000,"quantity":1}]}
```

Order Service tính tổng tiền từ các dòng chi tiết. Trạng thái hợp lệ: PENDING, CONFIRMED, SHIPPING, COMPLETED, CANCELLED. PUT gửi đủ các trường bắt buộc và toàn bộ mảng items.

Mã HTTP: tạo thành công 201, đọc/sửa 200, xóa 204, không tồn tại 404, dữ liệu sai 400, trùng SKU hoặc xóa dữ liệu đang dùng 409. Xóa ảnh trước sản phẩm; xóa sản phẩm trước danh mục/thương hiệu. Xóa đơn đồng thời xóa các dòng chi tiết.

Các test tự động nằm trong cấu trúc Maven chuẩn `src/test`, dùng H2 chỉ trong phạm vi kiểm thử. Chạy `.\mvnw.cmd test` tại mỗi service. Cần chạy thêm Postman với MySQL/SQL Server thật và chụp minh chứng theo yêu cầu nộp bài.

## Phân tích đề tài

Admin dự kiến: quản lý sản phẩm, khách hàng, đơn hàng, kho hàng, thanh toán và thống kê. Client dự kiến: tìm/xem điện thoại, quản lý tài khoản, giỏ hàng, đặt hàng và theo dõi đơn. Admin/Client là nhóm giao diện, không phải microservice.

Business microservices dự kiến: Product (catalog), Order (đơn hàng), Customer (khách và địa chỉ), Inventory (tồn kho và giữ hàng), Payment (giao dịch). Lab 02 chỉ triển khai Product và Order.

Hai quy trình liên service dự kiến: đặt hàng (Order lấy giá từ Product, giữ hàng qua Inventory); thanh toán (Payment nhận mã đơn và thông báo kết quả cho Order). Báo cáo nộp theo mẫu riêng của giảng viên; README chỉ ghi tóm tắt phân tích và hướng dẫn chạy.
