# Hang Mobile – Lab 04–05

Sinh viên: Nguyễn Thị Thu Hằng. Website bán điện thoại online, phát triển tiếp từ Lab 02–04.

## Cấu trúc và trạng thái hiện tại

| Thành phần | Database / vai trò | Cổng |
|---|---|---:|
| `backend/product-service` | MySQL `product_db`; danh mục, thương hiệu, giá và ảnh | 8081 |
| `backend/order-service` | SQL Server `order_db`; đơn và snapshot, điều phối giữ/hủy kho | 8082 |
| `backend/customer-service` | MySQL `customer_db`; khách hàng và địa chỉ | 8083 |
| `backend/inventory-service` | MySQL `inventory_db`; tồn thực tế, giữ/trừ/hoàn và Consumer | 8084 |
| `frontend` | React/Vite/Axios; Client và Admin | 5173 |
| RabbitMQ | Cài trên Windows cùng Erlang; Management | 5672 / 15672 |

Đã chuyển kho và Consumer từ Product sang Inventory. Inventory là nguồn tồn vận hành duy nhất: `available = onHand - reserved`, với `0 <= reserved <= onHand`. Cột `products.quantity` cũ được giữ làm snapshot, không còn cập nhật hoặc dùng để đặt hàng; Product API trả `quantity=null`. Client/Admin ghép catalog Product với tồn Inventory trong lớp services.

Đã tích hợp Customer vào đặt hàng: Client chọn khách/địa chỉ, Order kiểm tra hoạt động và quyền sở hữu địa chỉ bằng RestClient rồi lưu snapshot người nhận. Đã hiển thị kết quả xử lý kho trên Client/Admin và hỗ trợ gửi lại yêu cầu kho. Đã có tài khoản Admin giả lập tập trung phục vụ Lab05; chưa triển khai Auth Service, JWT hoặc Eureka. Word V2 và hình PNG giữ mốc thiết kế phần A.

## Cấu hình và chạy lại

Yêu cầu: JDK 21, Node.js tương thích Vite, MySQL/MariaDB XAMPP, SQL Server và RabbitMQ.

1. Bật MySQL, SQL Server, RabbitMQ; mở [Management](http://localhost:15672) (local mặc định `guest/guest`).
2. Giữ `.env` đang dùng. Khi cài mới, sao chép `.env.example` thành `.env` trong từng service/frontend rồi điền kết nối; không commit `.env`. Database riêng: `product_db`, `order_db`, `customer_db`, `inventory_db`.
3. Customer có SQL/dữ liệu mẫu tại [database/customer_db.sql](database/customer_db.sql). Inventory dùng [database/inventory_db.sql](database/inventory_db.sql).
4. Máy hiện tại đã chuyển dữ liệu. Trên máy mới chưa có dấu bàn giao, làm theo [hướng dẫn chuyển kho](docs/inventory-cutover.md) trước khi bật Consumer Inventory.
5. Mở **bốn terminal riêng**, chuyển vào từng thư mục bên dưới và chạy `.\mvnw.cmd spring-boot:run`. Nên bật Product và Inventory trước Order.

```text
D:\LTW3\NguyenThiThuHang-Microservices\backend\product-service
D:\LTW3\NguyenThiThuHang-Microservices\backend\inventory-service
D:\LTW3\NguyenThiThuHang-Microservices\backend\customer-service
D:\LTW3\NguyenThiThuHang-Microservices\backend\order-service
```

Terminal frontend:

```powershell
cd D:\LTW3\NguyenThiThuHang-Microservices\frontend
npm install
npm run dev -- --port 5173 --strictPort
```

Mở [Client](http://localhost:5173/products) hoặc [Admin](http://localhost:5173/admin). `VITE_INVENTORY_API_URL` mặc định `http://localhost:8084/api`; `INVENTORY_SERVICE_URL` trong Order mặc định `http://localhost:8084`. Customer cần chạy ở 8083; `CUSTOMER_SERVICE_URL` (Order) mặc định `http://localhost:8083`, `VITE_CUSTOMER_API_URL` mặc định `http://localhost:8083/api`. Khi thêm dòng kho, Inventory gọi Product qua `PRODUCT_SERVICE_URL`. Mỗi service chỉ truy cập database của mình; công cụ chuyển dữ liệu là công cụ offline riêng.

## Luồng nghiệp vụ và RabbitMQ

- Order kiểm tra khách đang hoạt động và địa chỉ thuộc đúng khách tại Customer; lấy tên, điện thoại, địa chỉ người nhận từ địa chỉ đã xác minh, không dùng các trường giao hàng tự gửi từ trình duyệt. Order lấy thông tin/giá tại Product, lưu ID đơn và giữ hàng đồng bộ tại Inventory trước khi commit. Thiếu hàng hoặc Inventory không sẵn sàng thì không xác nhận đơn thành công.
- Sau commit, Order phát message JSON trừ kho. Consumer Inventory chuyển lượng đã giữ sang đã trừ. Khi SQL rollback, Order gọi giải phóng theo cùng mã đơn; nếu Inventory đang mất kết nối thì cần đối soát bản ghi được ghi log.
- Hủy PENDING/CONFIRMED: Order tra cứu Inventory, lưu CANCELLED rồi phát message hoàn/giải phóng sau commit. Gửi lặp không tăng kho hoặc trừ lần hai; hủy đến trước chặn lần trừ đến sau. Đơn được giữ lịch sử, không xóa vật lý qua API.

Exchange durable **`hangmobile.stock.exchange`**, loại Direct:

| Producer → Consumer | Queue | Routing Key |
|---|---|---|
| Order → Inventory | `hangmobile.stock.queue` | `stock.deduct` |
| Order → Inventory | `hangmobile.stock.restore.queue` | `stock.restore` |
| Inventory → Order | `hangmobile.order.stock.queue` | `stock.deducted`, `stock.restored`, `stock.rejected` |

DTO gồm `orderId`, `items[{productId,quantity}]`. Consumer mới đọc được JSON/header cũ và message chưa có bước giữ; lịch sử đã chuyển ngăn trừ/hoàn lại. Product không còn dependency RabbitMQ hay Consumer. Inventory chỉ bật Consumer sau khi có dấu snapshot đã xác minh. `email.queue` vẫn là demo Lab04 trong Order, không gửi email thật.

Giới hạn hiện tại: chưa có outbox tự phát lại khi broker lỗi, chưa có hàng đợi lỗi; kết quả kho đã được gửi về Order. Đơn đã commit nhưng chưa gửi được message được ghi log để đối soát/phát lại; không tạo lại đơn vì đã có lượng giữ theo mã đơn. Khi gặp lỗi trong lúc bàn giao, dừng luồng ghi và đối soát Inventory, không nạp lại snapshot Product cũ lên kho đang vận hành.

## API và kiểm thử

- Customer: `/api/customers` và `/api/customers/{id}/addresses`; CRUD, tìm `q`, lọc `active`, phân trang. DELETE khách là ngừng hoạt động; địa chỉ phải thuộc đúng khách.
- Inventory: `/api/stock-items`, `/api/stock-items/{productId}`; lọc `productIds`, `active`, `lowStock`, phân trang. `PUT {"onHand":20,"active":true}` sửa tồn thực tế, không phải cộng thêm; không được giảm dưới lượng giữ. DELETE là ngừng hoạt động.
- Giữ hàng: POST `/api/stock-reservations` với `{"orderId":123,"items":[{"productId":1,"quantity":2}]}`. GET theo mã đơn; POST `/{orderId}/deduct` hoặc `/release` dùng body chỉ có `items`. Mỗi dòng 1–1000, tối đa 100 dòng, không lặp sản phẩm.
- HTTP: tạo mới 201; đọc/sửa/gửi lặp hợp lệ 200; xóa/ngừng hoạt động 204; validation 400; không tìm thấy 404; thiếu hàng/sai snapshot 409; lỗi service 502/503.
- Postman: [Inventory collection](docs/InventoryService.postman_collection.json), [đặt hàng với Customer](docs/OrderCustomer.postman_collection.json). Dùng dữ liệu và mã đơn riêng khi thử; không reset tồn trên dữ liệu đang vận hành.
- Chạy `.\mvnw.cmd test` trong từng backend; test mặc định dùng H2, không sửa dữ liệu thật. Chạy `npm run build` trong frontend. Công cụ migration có test: `python -m unittest discover -s database -p test_migrate_inventory.py`.

Tài liệu: [kiến trúc](docs/architecture.md), [bàn giao và kết quả kiểm chứng](docs/inventory-cutover.md), [Word V2](docs/NguyenThiThuHang_MS_V2.docx). Commit và push sau từng chức năng đã kiểm tra.

## Đặt hàng với Customer – Lab05

Khách hàng cần có `active=true` và địa chỉ đã tạo trong Customer. Client chọn khách/địa chỉ, xem trước người nhận rồi gửi:

```json
{"customerId":1,"addressId":1,"note":"Giao giờ hành chính","items":[{"productId":1,"quantity":1}]}
```

Order trả 400 nếu thiếu/sai ID, 404 nếu khách/địa chỉ không tồn tại hoặc không thuộc khách, 409 nếu khách ngừng hoạt động, 502 nếu Customer trả sai dữ liệu, 503 nếu không kết nối/timeout. Các lỗi Customer được kiểm tra trước khi lưu đơn/giữ hàng. Không còn dùng `customerName`, `phone`, `address` từ body tạo đơn.

SQL Server tự cập nhật schema khi chạy Order (`ddl-auto=update`); SQL tương đương tại [database/order_customer_migration.sql](database/order_customer_migration.sql). Hai cột ID mới nullable để giữ nguyên đơn cũ; không có khóa ngoại liên database và không tự gán khách/địa chỉ cho lịch sử. `customerName` trong đơn là snapshot **tên người nhận** (tối đa 150 ký tự), cùng số điện thoại/địa chỉ nhận từ Customer. Thay đổi/xóa địa chỉ hoặc ngừng hoạt động khách không sửa snapshot đơn đã lưu; đọc/hủy đơn cũ không phụ thuộc Customer đang chạy.

Kiểm chứng bước Customer: **25 test Order đạt**, gồm 9 test HTTP Customer (địa chỉ sai chủ, khách ngừng hoạt động, dữ liệu sai/timeout, snapshot bất biến và đơn cũ). Frontend build thành công. Đã chọn khách/địa chỉ và đặt đơn trên trình duyệt với Order H2 riêng; đối chiếu snapshot đúng, hủy đơn đưa tồn 20 → 19 → 20. Hai đơn SQL Server cũ giữ nguyên checksum/nội dung, bản ghi kho thử đã được dọn và các phiên kiểm thử đã dừng.

Lưu ý môi trường khi kiểm tra: cổng 8081 đang do ứng dụng Node khác sử dụng, nên phiên thử dùng Product 18081 và Order H2 18082 bằng tham số tạm. Không đổi cổng chuẩn hoặc .env thật; cần giải phóng cổng 8081 trước khi chạy Product theo cấu hình chính thức.

## Trạng thái xử lý kho – Lab05

Inventory gửi kết quả về Order sau khi commit kho. Order lưu `inventoryStatus`, `inventoryError`, `inventoryUpdatedAt`, độc lập với trạng thái đơn. Client theo dõi tại `/orders/{id}`; Admin có cột xử lý kho, chi tiết lỗi và nút **Gửi lại yêu cầu kho**. Cả hai tự cập nhật mỗi 5 giây; Admin chỉ chuyển giao/hoàn thành khi đã trừ kho thành công.

- `RESERVED`: đã giữ, chờ Consumer trừ; `DEDUCTED`: đã trừ.
- `RELEASE_PENDING`: đơn đã hủy, chờ giải phóng/hoàn; `RELEASED`: đã giải phóng (không nhất thiết đã từng trừ).
- `DEDUCT_FAILED` / `RELEASE_FAILED`: Inventory từ chối thao tác; kiểm tra dữ liệu/tồn rồi gửi lại. `UNKNOWN`: đơn cũ chưa đối soát, không tự suy đoán kết quả.

Khởi động lại **Inventory và Order** sau cập nhật. `ddl-auto=update` bổ sung cột; SQL tương đương ở [order_inventory_status_migration.sql](database/order_inventory_status_migration.sql). Không cần tạo lại database hoặc chạy lại migration chuyển kho.

Order kiểm tra mã đơn/snapshot sản phẩm, khóa dòng và bỏ qua kết quả lặp/đến muộn làm lùi trạng thái. Inventory chỉ ACK command sau khi broker xác nhận nhận kết quả; lỗi gửi làm command được giao lại, ledger ngăn trừ/hoàn lần hai. Kết quả đợi trong queue durable khi Order dừng; bật lại sẽ tiếp tục cập nhật.

Nếu Order đã lưu nhưng chưa phát được command do broker lỗi, Admin gửi lại hoặc POST `/api/orders/{id}/inventory/retry` (không body). Dùng cùng mã đơn/snapshot, không đặt lại đơn. Hiện chưa có outbox tự phát lại command hoặc DLQ; message sai định dạng/sai snapshot/không có đơn bị từ chối, cần kiểm tra log. API kho trực tiếp dành cho kiểm tra/đối soát không tự phát sự kiện; luồng đơn hàng dùng command RabbitMQ.

Thử tạm dừng kết quả: chạy Order với `ORDER_STOCK_RESULTS_ENABLED=false`, đặt đơn thử; trạng thái vẫn chờ, kết quả nằm trong `hangmobile.order.stock.queue`. Bỏ biến hoặc đặt `true`, khởi động lại Order rồi kiểm tra đã trừ; hủy đơn để kiểm tra đã giải phóng và tồn phục hồi. Chỉ dùng dữ liệu thử riêng.

Kiểm chứng mốc kết quả kho: 33 test Order và 24 test Inventory đạt; frontend build và lint các file thay đổi đạt. Đã thử RabbitMQ thật trong vhost riêng với Order/Inventory H2: tắt/bật Consumer kết quả, kết quả chờ trong queue rồi cập nhật, tồn 20 → 19 → 20, message lặp không thay đổi tồn; Client/Admin hiển thị đúng. Các phiên thử đã dừng, vhost thử đã xóa, không dùng database thật. Bốn lỗi lint frontend ghi nhận ở mốc này đã được sửa trong bước giao diện khách hàng bên dưới.

## Giao diện khách hàng và tài khoản giả lập – Lab05

Mở **Admin → Khách hàng** tại `/admin/customers`: xem danh sách/chi tiết, tìm tên/điện thoại/email, lọc trạng thái, phân trang 10 khách; thêm/sửa, ngừng hoạt động và bật lại qua biểu mẫu sửa. Phần chi tiết có thêm/sửa/xóa địa chỉ giao hàng. DELETE khách chỉ ngừng hoạt động; địa chỉ đã lưu trong đơn là snapshot, không bị sửa theo Customer. Customer Service phải chạy ở 8083; địa chỉ API vẫn cấu hình qua `VITE_CUSTOMER_API_URL`.

Thông tin tài khoản tại `frontend/src/services/authService.js`: `admin`, vai trò `Admin`, hiển thị trong menu quản trị và ghi rõ **Giả lập**. Không có mật khẩu hoặc cơ chế bảo vệ API ở bước này. Client tiếp tục chọn khách thật đang hoạt động từ Customer; mock user không tự gán customerId/addressId cho đơn.

Đã sửa 4 lỗi lint cũ: chuyển định dạng tiền sang module riêng, bỏ gán thừa trong phân trang khách, chuyển việc reset lựa chọn checkout sang thao tác đổi khách/tải lại. Request cũ được hủy và bỏ qua phản hồi muộn; đổi khách luôn xóa địa chỉ trước đó. Các biểu mẫu có validation, loading, thông báo thành công/lỗi; bảng có cuộn ngang trên màn hình nhỏ.

Kiểm tra mốc này: toàn frontend lint/build đạt, 8 test Customer H2 đạt. Đã thử UI thêm/sửa/ngừng/bật lại khách, thêm địa chỉ, phân trang, tìm theo điện thoại, lựa chọn người nhận, đổi khách nhanh khi request địa chỉ bị trì hoãn và tải lại để xóa lựa chọn cũ; dùng API Customer/H2 riêng, không sửa database thật. Các phần báo cáo Word/Excel tự kiểm thử và kiểm tra chéo sẽ thực hiện sau khi hoàn tất nghiệp vụ; chưa đánh dấu hoàn thành toàn bộ Lab05.

## Thanh toán COD và hoàn thành – Lab05

Đơn mới dùng `paymentMethod=COD`, `paymentStatus=UNPAID`, `paidAmount=0`. Client hiển thị trả tiền mặt khi nhận hàng; Admin mở chi tiết đơn đang `SHIPPING` và kho `DEDUCTED`, nhập số tiền thực tế rồi chọn **Xác nhận đã thu COD**. Chỉ khi số tiền bằng tổng tiền đã lưu, Order mới ghi `PAID`, `paidAmount`, `paidAt`; sau đó cho chuyển `COMPLETED` và lưu `completedAt`.

API: POST `/api/orders/{id}/payment/cod` với `{"amount":19990000}`. Số tiền dương, tối đa 13 chữ số nguyên/2 số thập phân; dữ liệu sai 400, không có đơn 404, sai số tiền hoặc chưa đủ điều kiện 409. Khóa dòng và transaction ngăn xác nhận đồng thời tạo hai lần thu; gửi lại cùng số tiền giữ nguyên thời điểm. Thu tiền/hoàn thành không phát thêm yêu cầu trừ kho. Đơn hủy trước giao hàng có thanh toán `CANCELLED`, không thu tiền; luồng này không xử lý hoàn tiền.

Khởi động lại Order để bổ sung cột (`ddl-auto=update`); SQL tương đương tại [order_cod_migration.sql](database/order_cod_migration.sql). Đơn cũ giữ `UNKNOWN`, không tự gán đã thanh toán hoặc ngày hoàn thành; cần đối soát riêng, không dùng chúng để thử luồng COD mới. Không tạo Payment Service hoặc tích hợp cổng thanh toán thật; đây là ghi nhận tiền mặt trong Order.

Client/Admin hiển thị trạng thái, số tiền và thời điểm thu/hoàn thành. Doanh thu chỉ tính đơn COD đã thu đủ tiền và hoàn thành, phân theo ngày hoàn thành; đơn cũ chưa đối soát không được tính như doanh thu đã thu. Collection OrderCustomer có nhóm COD để thử lại. Frontend có test điều kiện hiển thị/doanh thu: `node --test src/services/paymentStatus.test.js`.

Kiểm chứng COD: 41 test Order đạt (gồm số tiền sai/validation, điều kiện giao hàng/kho, rollback, xác nhận đồng thời và lặp, đơn cũ UNKNOWN); frontend lint/build và 2 test doanh thu/điều kiện thu đạt. Đã thử nút thu COD → hoàn thành trên Admin, xác nhận Client hiển thị tiền/thời điểm, doanh thu 19.990.000đ và tồn chỉ trừ một lần. Gửi lại xác nhận giữ nguyên paidAt/completedAt; hủy một đơn thử khác giải phóng kho và không thu tiền. Phiên kiểm thử dùng H2/vhost RabbitMQ riêng, không dùng database thật.
