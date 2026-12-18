# Tự kiểm thử Lab05 - Hang Mobile

Sinh viên: Nguyễn Thị Thu Hằng. MSSV: **2124110115**.

Mã nguồn kiểm thử: `aa789ce2f7137f65c1926f95cccd319d5c3d138e` (mốc COD). Phiên tích hợp bắt đầu 23:03 ngày 17/12/2026, giờ Việt Nam. Số liệu chi tiết và tên test tại [lab05-test-results.json](lab05-test-results.json).

File nộp: [NguyenThiThuHang_2124110115.xlsx](NguyenThiThuHang_2124110115.xlsx), đúng 3 sheet **CRUD**, **Technical**, **Business** theo mẫu trang 6–7 của Lab05. Giữ trạng thái Không đạt, Chưa kiểm thử và Không áp dụng khi phù hợp. Công thức đếm tự cập nhật khi sửa kết quả; dòng CRUD là một nhóm chức năng, không phải số lượng test JUnit.

## Kết quả đã thực hiện

| Nhóm | Kết quả |
|---|---|
| Product | 2 test đạt, đã chạy lại từ build sạch |
| Order | 41 test đạt |
| Customer | 8 test đạt |
| Inventory | 24 test đạt |
| Frontend | lint/build đạt; 2 test thanh toán/doanh thu đạt |
| Công cụ chuyển kho | 4 test đạt với console UTF-8 |
| Tích hợp bốn service | 18 kiểm tra đạt, ứng dụng thật và RabbitMQ thật |
| Database thật | Schema Order đủ 8 cột; 12 kiểm tra luồng native đạt ngày 18/12 |

Tổng test backend hiện tại: **75**. Không cộng báo cáo `StockServiceTests` cũ đã bị gỡ khỏi Product vào kết quả mới. Test tích hợp dùng bốn database H2 file riêng và vhost RabbitMQ tạm, cổng 18081–18084. Không thay đổi `.env`, database nghiệp vụ hoặc queue vận hành. Các tiến trình/vhost thử đã được dọn sau khi kiểm tra giao diện.

## Dẫn chứng tích hợp

- `CRUD_CATEGORIES`, `CRUD_BRANDS`, `CRUD_PRODUCTS_IMAGES`: danh sách, chi tiết, thêm/sửa/xóa; chặn tên trống, trùng SKU, giá âm, URL ảnh không hợp lệ và xóa danh mục còn liên kết.
- `CRUD_CUSTOMERS_ADDRESSES`: CRUD khách/địa chỉ, ngừng/bật lại, tìm/lọc/phân trang, kiểm tra chủ sở hữu địa chỉ và contact trùng.
- `CRUD_STOCK`: thêm/đọc/sửa/ngừng/bật lại tồn, lọc và validation không âm.
- `NO_OVERSELL`: đặt 21 khi tồn 20 trả 409, không tạo đơn hoặc đổi tồn.
- `CONSUMER_PAUSED`, `CONSUMER_RESUMED`: Order giữ RESERVED khi Consumer kết quả tắt. Tồn đã trừ 20 xuống 18, kết quả nằm chờ trong durable queue. Khởi động lại Order đọc dữ liệu cũ và cập nhật DEDUCTED.
- `CANCEL_AND_DUPLICATE`: hủy đưa tồn 18 về 20. Trừ/hoàn lặp và message trừ đến sau hủy không thay đổi tồn.
- `SNAPSHOT_AND_PRICE`: giá lấy từ Product, người nhận lấy từ Customer. Sửa địa chỉ Customer không sửa snapshot đơn đã lưu.
- `COD_COMPLETION`: đơn thử #33 thu 19.990.000đ rồi hoàn thành. Thu sai tiền/hoàn thành trước thu bị chặn. Gửi lại giữ nguyên paidAt/completedAt, tồn không bị trừ thêm. Không xóa/hủy đơn đã hoàn thành.
- `UNAVAILABLE_CUSTOMER`, `UNAVAILABLE_PRODUCT`, `UNAVAILABLE_INVENTORY`: dừng lần lượt tiến trình thật, Order trả 503 và không tăng số đơn. Khởi động lại từng service thành công.
- `FINAL_BALANCE`: tồn cuối 19, reserved=0 sau một đơn hoàn thành và một đơn hủy.

Chrome đã hiển thị Client theo dõi #33 là COMPLETED/DEDUCTED/PAID; Admin có 2 đơn, doanh thu 19.990.000đ và tồn 19. Danh sách khách có 2 bản ghi thử, tài khoản Admin hiển thị Giả lập. Tìm sản phẩm không khớp trả 0, tìm Phone trả 1; tìm mã đơn 33 chỉ còn một dòng. Không gửi đơn mới trên database thật để thử giao diện.

## Cập nhật schema và kiểm thử database thật

**T16 - Đạt (17/12/2026):** đã áp dụng hai migration [trạng thái kho](../database/order_inventory_status_migration.sql) và [COD](../database/order_cod_migration.sql) trong transaction vào SQL Server. Đủ 8 cột `inventory_status`, `inventory_error`, `inventory_updated_at`, `payment_method`, `payment_status`, `paid_amount`, `paid_at`, `completed_at`. Kiểm tra JDBC metadata sau commit đạt; đối chiếu giữ nguyên thông tin/tổng tiền của 2 đơn cũ. Trạng thái mới của đơn lịch sử là UNKNOWN, không tự đánh dấu đã thu COD. Không đổi mật khẩu hoặc `.env`.

**T17 - Đạt (2026-12-18):** chạy đủ **12 kiểm tra** với bốn ứng dụng thật, ba database MySQL/MariaDB XAMPP và SQL Server `order_db`, RabbitMQ thật với vhost riêng. Cả 4 service khởi động với `ddl-auto=validate`, không tự sửa schema. Sản phẩm thử #3, khách #4, nhãn `LAB05-TEST-20261218-223541`.

| Kiểm tra | Kết quả |
|---|---|
| N01 Schema native | Cả 4 service khởi động và validate schema đạt |
| N02 Dữ liệu thử | Tạo catalog, khách, địa chỉ và kho riêng qua API |
| N03 Không bán vượt tồn | Yêu cầu 21 khi tồn 20 trả 409; không đổi tồn/giữ hàng |
| N04 Trừ kho qua RabbitMQ | Đặt 2 máy; Order DEDUCTED, tồn 20 → 18 |
| N05 Hủy/hoàn kho | Đơn #4 CANCELLED/RELEASED, tồn 18 → 20, thanh toán CANCELLED |
| N06 Điều kiện COD | Chặn hoàn thành khi chưa thu và chặn thu sai số tiền |
| N07 Thu COD/hoàn thành | Đơn #5 PAID/COMPLETED, thu 19.990.000đ |
| N08 Gửi lại thao tác | paidAt/completedAt không đổi; không thu/trừ kho hai lần |
| N09 Bảo vệ lịch sử | Không cho hủy/xóa đơn hoàn thành; tồn cuối 19, reserved=0 |
| N10 Khởi động lại Order | SQL Server giữ nguyên paidAt/completedAt và trạng thái kho |
| N12 Đối chiếu đơn cũ | 2 đơn có trước phiên thử giữ nguyên response bằng đối chiếu SHA-256 |
| N11 Ngừng hoạt động dữ liệu thử | Sản phẩm/khách/kho thử được ngừng hoạt động |

Dữ liệu minh chứng và ID trong `nativeIntegration` của [JSON](lab05-test-results.json). Đã dừng các JVM thử và xóa vhost thử; MySQL/SQL Server/RabbitMQ vẫn chạy để dùng dự án. Không đổi `.env`, không tiêu thụ queue vận hành.

Lần 17/12 gặp lỗi `FOR UPDATE OF` khi tạo địa chỉ Customer trên MariaDB/XAMPP. Đã sửa CustomerRepository dùng `FOR UPDATE` như Inventory; 8 test Customer chạy lại ngày 18/12 đạt, luồng native hiện tạo địa chỉ và ngừng hoạt động khách thành công. Lần 18/12 trước đó bị chặn vì database tắt; đây là lịch sử trong `nativeAttempts`, không phải kết quả cuối.

Giữ **2 đơn thử #4/#5** để đối chiếu, sản phẩm/khách/kho thử đã ngừng hoạt động. **Đơn COD thử #5 cộng 19.990.000đ vào doanh thu dashboard; đây là dữ liệu thử, không phải doanh thu thực.** Sản phẩm/khách thử dang dở có đúng nhãn `LAB05-TEST-20261217-232857` cũng đã ngừng hoạt động. Danh mục/thương hiệu và địa chỉ thử được giữ để tham chiếu; không xóa dữ liệu cũ.

Chạy lại (sẽ tạo thêm dữ liệu/đơn thử):

```powershell
$env:PYTHONIOENCODING='utf-8'
python database/test_native_lab05.py
```

Scheduler là phần khuyến khích, chưa triển khai nên ghi Không áp dụng. Chưa thực hiện kiểm tra chéo của sinh viên khác, không tạo kết quả kiểm tra chéo giả. Chưa thử dừng broker Windows đang được dùng chung; lỗi publisher/confirm có kiểm thử giả lập trong JUnit. Bản lab chưa có outbox tự phát lại command hoặc DLQ, không coi các tính năng này là đã hoàn thành.

Lần chạy test migration đầu dùng console cp1252 gây lỗi in tiếng Việt. Chạy lại cùng test với `PYTHONIOENCODING=utf-8` đạt 4/4; không chạy chuyển kho thật trong phiên này.

## Chạy lại

Trong từng backend, dùng JDK 21 và chạy:

```powershell
.\mvnw.cmd clean test dependency:build-classpath '-Dmdep.includeScope=test' '-Dmdep.outputFile=target/test-classpath.txt'
```

Từ thư mục gốc, bật RabbitMQ Management local và chạy:

```powershell
$env:PYTHONIOENCODING='utf-8'
python database/test_system_lab05.py
python -m unittest discover -s database -p test_migrate_inventory.py
```

`test_system_lab05.py` dùng H2 riêng, kiểm tra cổng trống, không dùng schema nghiệp vụ. Management mặc định local `guest/guest`; có thể cấu hình `LAB05_RABBIT_MANAGEMENT`, `LAB05_RABBIT_USER`, `LAB05_RABBIT_PASSWORD`. AMQP thử dùng localhost:5672. JSON/log mỗi lần chạy nằm trong `tmp/lab05-system-*`, không commit dữ liệu tạm. Thêm `--keep-running` khi cần xem UI, sau đó tạo file `stop` tại thư mục phiên thử được in ra hoặc nhấn Ctrl+C.

Trong frontend:

```powershell
npm run lint
node --test src/services/paymentStatus.test.js
npm run build
```

Để xem UI với phiên H2, truyền các biến VITE API tạm theo cổng 18081/18082/18083/18084 rồi chạy Vite ở 5173; giữ `.env` thật. Excel đã cập nhật T16/T17 sang Đạt theo phiên native thành công; Scheduler vẫn Không áp dụng. Kiểm tra chéo phải do sinh viên trong nhóm thực hiện trên project thực tế và lưu file riêng theo tên Lab05 yêu cầu.


## Rà soát F–H cuối ngày 18/12/2026

- Chạy lại E2E trên môi trường H2/vhost riêng: 18/18 đạt, JVM/vhost thử đã dọn. Các phiên H2 không ghi vào database thật.
- Hai collection Product (32 request) và Customer (18 request) được gửi HTTP đến ứng dụng thật dùng H2; cả 50 request và 67 assertion đạt. Dùng runner Node vm giới hạn hỗ trợ các lời gọi pm trong collection, không dùng Postman Desktop hoặc Newman. Không coi đây là kiểm chứng UI Postman; collection đã sẵn để import.
- Kết quả native 12/12 ngày 18/12 và các bộ test đã chạy trước vẫn giữ nguyên phạm vi, không chạy lại để tạo thêm đơn thật. Minh chứng UI trước đó vẫn thuộc phiên H2 đã ghi, không giả lập một lượt UI mới.
- Excel giữ đúng CRUD, Technical, Business; bổ sung minh chứng HTTP và ghi rõ G chưa thực hiện. README rút gọn và Word V2 cập nhật hiện trạng bốn service, COD, giới hạn, kết quả F–H.
- G chưa hoàn thành: sinh viên xác nhận không kiểm tra project khác. Không có file kiểm tra chéo và không ghi kết quả giả.
- H đã chuẩn bị tài liệu tại workspace; sinh viên tự commit/push. Chưa nộp vào link giảng viên vì chưa được cung cấp link/thao tác nộp.

Bản Excel trong docs đã được đồng bộ với bản bàn giao `outputs/lab05-fgh/NguyenThiThuHang_2124110115.xlsx`. Hai bản cùng nội dung; chỉ nộp một bản trong gói tài liệu.
