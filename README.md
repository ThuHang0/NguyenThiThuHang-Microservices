# Hang Mobile – Lab05

Nguyễn Thị Thu Hằng – MSSV **2124110115**. Đề tài: quản lý bán hàng, cửa hàng điện thoại online. Phát triển tiếp từ Lab02–04.

## Kiến trúc và công nghệ

| Thành phần | Cổng | Database / nhiệm vụ |
|---|---:|---|
| Product | 8081 | MySQL/MariaDB product_db: danh mục, thương hiệu, sản phẩm, ảnh và giá |
| Order | 8082 | SQL Server order_db: snapshot đơn, trạng thái kho và COD |
| Customer | 8083 | MySQL/MariaDB customer_db: khách hàng, địa chỉ |
| Inventory | 8084 | MySQL/MariaDB inventory_db: giữ/trừ/hoàn, tồn khả dụng, Consumer |
| Frontend | 5173 | React/Vite, Axios, React Router; Client/Admin |
| RabbitMQ | 5672 / 15672 | AMQP / Management |

Backend dùng Java 21, Spring Boot, JPA/Hibernate, Validation, RestClient và Spring AMQP. Mỗi service quản lý database riêng. Inventory là nguồn tồn duy nhất; Product quantity chỉ giữ snapshot cũ. Admin dùng mock authentication tập trung; chưa triển khai Auth/JWT, Eureka, outbox, DLQ hoặc Scheduler.

## Chức năng và quy trình

- CRUD catalog/ảnh, khách/địa chỉ; tìm kiếm/lọc/phân trang ở các chức năng tương ứng, validation và xử lý lỗi.
- Đặt hàng: Order xác minh Customer/Product, gọi Inventory giữ hàng; RabbitMQ xử lý trừ kho và trả kết quả cho Order.
- Hủy trước giao hàng: giải phóng/hoàn kho qua message, chống trừ/hoàn lặp.
- COD: SHIPPING và DEDUCTED → thu đúng tổng snapshot → PAID → COMPLETED. Lưu số tiền/thời điểm; thao tác lặp không thu hoặc trừ kho thêm.
- Client xem ảnh/tồn/đặt và theo dõi đơn; Admin quản lý, xử lý đơn và thống kê doanh thu COD đã thu đủ, hoàn thành.

## Chạy dự án

Bật MySQL/XAMPP, SQL Server và RabbitMQ. Cấu hình theo .env.example; không commit .env thật. Trong **4 terminal riêng**, cd vào từng thư mục backend/product-service, order-service, customer-service, inventory-service rồi chạy:

```powershell
.\mvnw.cmd spring-boot:run
```

Consumer Inventory cần dữ liệu đã chuyển và marker xác minh; xem [bàn giao kho](docs/inventory-cutover.md). Database Order đã bổ sung cột kho/COD bằng các migration trong database/. Không bật hai Consumer Product/Inventory cùng xử lý queue kho.

Trong frontend:

```powershell
npm install
npm run dev -- --port 5173 --strictPort
```

Mở [Client](http://localhost:5173/products), [Admin](http://localhost:5173/admin), [RabbitMQ](http://localhost:15672). Nếu cổng đang dùng, kiểm tra tiến trình trước khi chạy thêm service.

## Kiểm thử và tài liệu F–H

Đã đạt 75 test backend, 2 test frontend, lint/build, 4 test migration; 18 kiểm tra tích hợp H2 chạy lại; 12 kiểm tra trên database thật. Hai collection Product/Customer bổ sung đã đạt 50 HTTP request và 67 assertion trên H2 bằng runner Node vm giới hạn, chưa chạy Postman Desktop.

- [Excel tự kiểm thử](docs/NguyenThiThuHang_2124110115.xlsx): CRUD, Technical, Business.
- [Báo cáo và phạm vi](docs/lab05-system-test.md), [dữ liệu kết quả](docs/lab05-test-results.json), [hướng dẫn tự thử](docs/lab05-huong-dan-tu-kiem-thu.md).
- [Word phân tích thiết kế V2](docs/NguyenThiThuHang_MS_V2.docx).
- Collection trong docs: ProductService, CustomerService, InventoryService, OrderCustomer; import Postman và dùng dữ liệu thử riêng theo hướng dẫn.
- Chạy lại: database/test_system_lab05.py dùng H2/vhost riêng; database/test_native_lab05.py dùng DB thật, tạo thêm đơn thử. Chuẩn bị classpath theo báo cáo kiểm thử.

Giữ đơn native thử #4/#5; #5 cộng **19.990.000đ tiền thử** vào doanh thu dashboard. Khách/sản phẩm/kho thử đã ngừng hoạt động; hai đơn cũ không đổi.

**G chưa thực hiện:** sinh viên xác nhận không kiểm tra project khác, chưa có Excel kiểm tra chéo. **H:** tài liệu đã cập nhật tại workspace; sinh viên tự commit/push và nộp vào link GV. Chưa coi toàn bộ Lab05 hoàn thành khi còn thiếu kiểm tra chéo/nộp bài.

[Gói tài liệu để nộp](outputs/lab05-fgh/NguyenThiThuHang_2124110115_TaiLieuLab05.zip) và [các bước bàn giao còn lại](docs/lab05-ban-giao.md). Excel trong docs đã đồng bộ với bản bàn giao; chỉ nộp một bản.
