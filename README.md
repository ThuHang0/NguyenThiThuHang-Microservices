# Hang Mobile – Lab 03

Sinh viên: Nguyễn Thị Thu Hằng. Đề tài: Website quản lý bán điện thoại online, phát triển tiếp từ Lab 02.

## Cấu trúc và công nghệ

- `backend/product-service`: Spring Boot, MySQL (`product_db`), cổng **8081**; quản lý danh mục, thương hiệu, sản phẩm và ảnh sản phẩm.
- `backend/order-service`: Spring Boot, SQL Server (`order_db`), cổng **8082**; quản lý đơn hàng và chi tiết đơn hàng.
- `frontend`: ReactJS, Vite, Axios, React Router; dùng chung cho Client và Admin, cổng **5173**.

## Nội dung Lab 03

- Chuẩn hóa API bằng Request/Response DTO, Validation và xử lý lỗi tập trung.
- Order Service gọi Product Service bằng RestClient để kiểm tra sản phẩm, lấy tên và giá, tính tổng tiền, lưu đơn và chi tiết đơn.
- Client: xem/tìm điện thoại, thêm vào giỏ, nhập thông tin giao hàng và đặt hàng.
- Admin: thống kê, CRUD danh mục, thương hiệu, sản phẩm, ảnh sản phẩm; xem chi tiết và cập nhật trạng thái đơn.
- Cấu hình CORS tập trung; địa chỉ API được khai báo qua cấu hình và biến môi trường.

## Cấu hình và chạy

Yêu cầu: JDK 21, Node.js tương thích với Vite trong dự án, MySQL và SQL Server.

1. Tạo database `product_db` trong MySQL và `order_db` trong SQL Server; bật hai dịch vụ database.
2. Sao chép `.env.example` thành `.env` trong từng backend và trong `frontend`, điền thông tin phù hợp. Giữ cấu hình hiện có nếu đã chạy được. Không commit `.env` chứa mật khẩu.
3. Kiểm tra `SQLSERVER_URL` đúng cổng TCP của máy; `services.product.url` trong cấu hình Order Service trỏ tới `http://localhost:8081`. CORS của cả hai backend cho phép `http://localhost:5173`.
4. Từ thư mục gốc dự án, mở ba terminal riêng và chạy:

**Product Service:**

```powershell
cd backend/product-service
.\mvnw.cmd spring-boot:run
```

**Order Service:**

```powershell
cd backend/order-service
.\mvnw.cmd spring-boot:run
```

**Frontend:**

```powershell
cd frontend
npm install
npm run dev -- --port 5173 --strictPort
```

Giữ cả ba terminal đang chạy. Mở [cửa hàng](http://localhost:5173/products) hoặc [Admin](http://localhost:5173/admin).

## Kiểm tra

- Postman: `http://localhost:8081/api/categories`, `/api/brands`, `/api/products`, `/api/product-images`; đơn hàng tại `http://localhost:8082/api/orders`.
- Tạo đơn bằng POST `/api/orders`: gửi thông tin khách hàng và `items` gồm `productId`, `quantity`. Giá và tổng tiền do backend xác định.
- Đổi trạng thái bằng PATCH `/api/orders/{id}/status`, ví dụ `{"status":"CONFIRMED"}`. Luồng: PENDING → CONFIRMED → SHIPPING → COMPLETED; cho phép hủy từ PENDING hoặc CONFIRMED.
- Chạy `.\mvnw.cmd test` trong từng backend (test dùng H2); chạy `npm run build` trong `frontend`.
- Chuẩn bị khoảng 5–20 bản ghi cho mỗi bảng cần thiết, tùy đặc điểm dữ liệu; kiểm tra nghiệp vụ trên giao diện và API.

Commit và Push cùng lúc sau khi hoàn thành, kiểm tra từng giai đoạn hoặc chức năng.
