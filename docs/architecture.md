# Kiến trúc Hang Mobile – Lab 05

Sinh viên: Nguyễn Thị Thu Hằng. MSSV: 2124110115.

## 1. Phạm vi và trạng thái

Chốt **4 Business Microservices** cho giai đoạn 1: Product, Order, Customer và Inventory. Frontend React và RabbitMQ là thành phần giao diện/hạ tầng, không tính vào 4 service nghiệp vụ.

Đã triển khai 4 service độc lập. Product quản lý catalog; Order đã giữ hàng và kiểm tra hủy qua RestClient Inventory, phát message sau commit. Dữ liệu kho và Consumer đã bàn giao sang Inventory; Product chỉ giữ snapshot cũ để đối chiếu. Customer đã nối vào luồng đặt hàng bằng RestClient và giao diện chọn khách/địa chỉ; outbox và sự kiện kết quả kho tiếp tục ở bước sau.

| Service / thư mục backend | Port chốt | Database riêng | Trách nhiệm đích |
|---|---:|---|---|
| Product / `product-service` | 8081 | MySQL `product_db` | Danh mục, thương hiệu, sản phẩm, SKU, giá, cấu hình và ảnh |
| Order / `order-service` | 8082 | SQL Server `order_db` | Đơn và chi tiết, snapshot khách/giá, trạng thái, điều phối đặt/hủy, ghi nhận COD |
| Customer / `customer-service` | 8083 | MySQL `customer_db` | Khách hàng, trạng thái hoạt động, địa chỉ giao hàng |
| Inventory / `inventory-service` | 8084 | MySQL `inventory_db` | Nhập/điều chỉnh kho, giữ hàng, trừ/hoàn kho, lịch sử xử lý theo mã đơn |

Frontend dùng port 5173. RabbitMQ dùng 5672; Management dùng 15672. Các ứng dụng khác trên máy cần tránh các port đã chốt cho bài.

## 2. Sơ đồ giao tiếp

```mermaid
flowchart TB
    FE["React Client + Admin :5173"]
    P["Product :8081"]
    O["Order :8082"]
    C["Customer :8083"]
    I["Inventory :8084"]
    R["RabbitMQ :5672"]
    PD[("product_db / MySQL")]
    OD[("order_db / SQL Server")]
    CD[("customer_db / MySQL")]
    ID[("inventory_db / MySQL")]
    FE -->|REST API| P
    FE -->|REST API| O
    FE -->|REST API| C
    FE -->|REST API| I
    O -->|RestClient: giá, sản phẩm| P
    O -->|RestClient: khách, địa chỉ| C
    O -->|RestClient: giữ hàng, tra cứu giữ hàng| I
    I -->|RestClient: kiểm tra sản phẩm khi tạo dòng kho| P
    O -->|JSON: trừ / giải phóng hàng| R
    R -->|Stock Consumer| I
    I -->|JSON: kết quả xử lý kho| R
    R -->|Kết quả kho| O
    P --> PD
    O --> OD
    C --> CD
    I --> ID
```

Không có kết nối trực tiếp giữa service và database của service khác. ID liên service là giá trị tham chiếu; khóa ngoại chỉ nằm trong cùng database.

## 3. Quyền sở hữu dữ liệu

- **Product:** `categories`, `brands`, `products`, `product_images`. Giá và trạng thái kinh doanh do Product quản lý. `products.quantity` hiện có sẽ được chuyển khỏi vai trò nguồn tồn kho khi Inventory hoạt động.
- **Order:** `orders`, `order_items`; bổ sung `customer_id`, `address_id`, snapshot người nhận, `inventory_status`, khóa yêu cầu chống tạo đơn lặp và bản ghi phát sự kiện chờ gửi. Tổng tiền lấy từ giá Product tại thời điểm đặt, không lấy giá do trình duyệt gửi.
- **Customer:** `customers`, `customer_addresses`; địa chỉ phải thuộc đúng khách và khách phải đang hoạt động.
- **Inventory:** `stock_items` theo `product_id`; trạng thái giữ/xử lý đơn và chi tiết sản phẩm theo đơn. Chuyển `processed_stock_orders`, `processed_stock_order_items` cùng dữ liệu xử lý cũ sang `inventory_db` để giữ cơ chế chống trùng.

Inventory là **nguồn tồn kho duy nhất**: `available = on_hand - reserved`, với `0 <= reserved <= on_hand`. Giữ hàng phải nguyên tử cho toàn bộ danh sách và khóa theo sản phẩm để tránh bán vượt tồn khi nhiều khách cùng đặt.

Frontend sẽ lấy danh mục/giá từ Product và ghép số lượng khả dụng từ Inventory theo `productId`; phần ghép nằm trong lớp `services`, không tạo thêm backend chỉ để ghép dữ liệu. Trường `quantity` trong view model Client là số lượng khả dụng, không phải một bản tồn kho được sửa riêng tại Product.

## 4. Hai quy trình nghiệp vụ được chốt

### 4.1. Đặt hàng

1. Client gửi khóa yêu cầu ổn định, khách/địa chỉ và các dòng `productId`, `quantity`.
2. Order dùng RestClient kiểm tra khách/địa chỉ ở Customer và lấy tên, giá, trạng thái ở Product. Lưu đơn nháp PENDING, `inventory_status=CHECKING` để có mã đơn cố định.
3. Order gọi Inventory giữ hàng bằng `orderId`; cùng mã đơn và nội dung phải trả lại cùng kết quả. Thiếu hàng trả lỗi nghiệp vụ, không xác nhận đơn thành công. Khi timeout, tra cứu lại bằng mã đơn thay vì giữ lần nữa với mã mới.
4. Giữ hàng thành công: Order cập nhật `inventory_status=RESERVED` và ghi sự kiện `stock.deduct` trong cùng transaction; chỉ phát sau commit. Tác vụ gửi có thể phát lại sự kiện chờ khi broker phục hồi.
5. Inventory nhận message, chuyển hàng đã giữ sang đã trừ đúng một lần; trả sự kiện kết quả. Order cập nhật `inventory_status=DEDUCTED`. Số khả dụng đã giảm từ bước giữ nên không nhận vượt tồn khi Consumer tạm dừng.

Đơn CHECKING do lỗi giữa các bước cần được đối soát theo mã đơn để tiếp tục hoặc giải phóng giữ hàng; không coi các transaction ở hai database là một transaction chung.

### 4.2. Hủy đơn và hoàn kho

1. Order khóa bản ghi, kiểm tra đơn còn PENDING/CONFIRMED và điều kiện thanh toán COD; đơn SHIPPING/COMPLETED không được hủy qua chức năng này.
2. Order dùng RestClient tra cứu trạng thái giữ/trừ kho ở Inventory. Nếu chưa xác định được do mất kết nối, trả thông báo phù hợp và chưa kết luận hoàn kho thành công.
3. Order lưu CANCELLED, đánh dấu `inventory_status=RELEASE_PENDING` và ghi sự kiện `stock.restore` trong cùng transaction; phát sau commit.
4. Inventory giải phóng hàng đang giữ hoặc hoàn đúng lượng đã trừ. Hủy đến trước lần trừ sẽ tạo dấu hủy để chặn lần trừ đến sau; message lặp không tăng kho lần nữa.
5. Inventory phát kết quả; Order cập nhật `inventory_status=RELEASED`. UI phân biệt đơn đã hủy với kho đang chờ xử lý.

Trạng thái đơn hiện có được giữ: PENDING → CONFIRMED → SHIPPING → COMPLETED; CANCELLED là nhánh kết thúc. Thanh toán giai đoạn 1 chọn COD và ghi nhận trong Order; chưa tách thêm Payment Service.

## 5. Hợp đồng giao tiếp dự kiến cho phần B–C

| Loại | Caller → Owner | API / nội dung |
|---|---|---|
| RestClient | Order → Product | GET `/api/products/{id}`: tên, giá, trạng thái |
| RestClient | Order → Customer | GET `/api/customers/{id}` và `/api/customers/{id}/addresses/{addressId}` |
| RestClient | Order → Inventory | POST `/api/stock-reservations`; GET `/api/stock-reservations/{orderId}` |
| RestClient | Inventory → Product | GET `/api/products/{id}` trước khi tạo dòng kho |
| REST từ UI | Frontend → Inventory | Quản lý kho, đọc tồn khả dụng theo danh sách mã sản phẩm |

URL service đặt trong `application.properties` qua `services.product.url`, `services.customer.url`, `services.inventory.url`, có thể lấy từ biến môi trường. Frontend mở rộng cấu hình Axios bằng `VITE_CUSTOMER_API_URL`, `VITE_INVENTORY_API_URL` bên cạnh hai URL hiện có.

Exchange nghiệp vụ giữ tên **`hangmobile.stock.exchange`**, loại **Direct**, durable. Mỗi Queue durable được Binding với routing key tương ứng:

| Producer → Consumer | Queue | Routing Key | DTO / kết quả |
|---|---|---|---|
| Order → Inventory | `hangmobile.stock.queue` | `stock.deduct` | `StockDeductionMessage`: `orderId`, `items[{productId,quantity}]` |
| Order → Inventory | `hangmobile.stock.restore.queue` | `stock.restore` | `StockRestorationMessage`: cùng cấu trúc mã đơn và chi tiết |
| Inventory → Order | `hangmobile.order.stock.queue` | `stock.deducted`, `stock.restored`, `stock.rejected` | `StockResultMessage`: mã đơn, thao tác, kết quả và lý do nếu có |

Hai routing key yêu cầu hiện có được giữ khi chuyển Consumer sang Inventory. `email.queue` là demo Lab 04 trong Order, không tính thành service nghiệp vụ hoặc thay thế hai quy trình trên.

Xử lý lặp dựa trên mã đơn và thao tác; kiểm tra nội dung với snapshot đã giữ/trừ. Lỗi đầu vào, không tồn tại, xung đột/thiếu hàng, service không sẵn sàng trả mã HTTP/thông báo phù hợp; chi tiết nội bộ chỉ ghi log, không trả mật khẩu hoặc thông tin kết nối cho Client.

## 6. Cấu trúc và kế hoạch chuyển đổi

```text
backend/
  product-service/    # đang có
  order-service/      # đang có
  customer-service/   # đã có CRUD ở phần B
  inventory-service/  # đã có API kho/giữ/trừ/hoàn ở phần B
frontend/             # một dự án React cho Client và Admin
docs/                 # kiến trúc và báo cáo Word
database/             # customer_db.sql và inventory_db.sql
```

Mỗi service dùng các package theo nhu cầu: `controller`, `service`, `repository`, `entity`, `dto`, `exception`, `config`; `client` và `messaging` chỉ thêm ở nơi có sử dụng. Dùng cùng quy ước package `com.example.<service>_service` như hai service hiện có.

Thứ tự triển khai sau phần A:

1. Customer: tạo service/database riêng, CRUD và địa chỉ, DTO/Validation; giữ hai service cũ chạy được.
2. Inventory: database riêng; chuyển số lượng, snapshot xử lý và dấu hủy hiện có. Đối chiếu số lượng/trạng thái trước và sau chuyển, không xóa dấu xử lý cũ.
3. Chuyển Consumer: tạm dừng luồng đặt/hủy khi bàn giao; dừng Consumer tồn kho trong Product rồi mới bật Consumer Inventory. Không để hai service cùng tiêu thụ Queue tồn kho. Giữ các message đang chờ để xử lý tại đúng chủ dữ liệu.
4. Nối RestClient giữ hàng/khách và sự kiện kết quả; chuyển Frontend sang tồn khả dụng từ Inventory. Chỉ bỏ nguồn `Product.quantity` và code cũ sau khi dữ liệu, API, message chờ và test đã đối chiếu thành công.
5. Hoàn thiện nghiệp vụ, UI và kiểm thử Lab 05; commit/push sau mỗi chức năng đã kiểm tra.

## 7. Rà soát phần A

- Đã chốt tên, trách nhiệm, port và database của 4 service; sơ đồ và hai quy trình đích ở trên.
- Hiện có hai backend độc lập, một frontend; các package DTO, client, messaging đã được sử dụng đúng vai trò.
- `.env` của backend/frontend đã được `.gitignore` loại trừ; `.env.example` dùng để hướng dẫn cấu hình. Không đưa mật khẩu thật vào tài liệu.
- Đã bỏ README mẫu React/Vite, App.css và hai SVG mẫu không còn được import. Đã bỏ `OrderService.save(Long, Order)` và `CatalogService.allProduct()` không còn được controller hoặc test gọi; API hiện có tiếp tục dùng DTO và quy tắc cập nhật trạng thái.
- Thông tin người dùng giả lập đã tập trung trong `frontend/src/services/authService.js` và hiển thị ở Admin. Chưa triển khai Auth Service, JWT, Spring Security hoặc Eureka ở giai đoạn này. Mobile tùy chọn; Scheduler thông báo là phần khuyến khích.

Phần A hoàn thành ở mức chốt thiết kế và kế hoạch. Sau bước Inventory ở phần B, có 4 service có thể chạy độc lập. Kho và Consumer đã ở Inventory; Order giữ hàng tại Inventory và frontend lấy tồn từ Inventory. Customer và kết quả kho đã tích hợp ở các mốc tiếp theo bên dưới. Word V2 lưu mốc thiết kế phần A. Customer trả `active` để Order kiểm tra khi tích hợp; DELETE khách là ngừng hoạt động, không xóa mã tham chiếu. Chi tiết API/cách chạy ở README gốc.

## 8. Mốc Inventory phần B

Đã có `/api/stock-items`, `/api/stock-reservations`, tra cứu, trừ và giải phóng/hoàn theo mã đơn; DTO, validation, transaction, khóa dòng và chống lặp. Thêm dòng kho dùng RestClient xác minh Product; các API giữ/trừ/hoàn làm việc với dữ liệu Inventory. Trạng thái sản phẩm/khách sẽ do Order kiểm tra trước khi giữ ở phần C. SQL, cách chạy và collection Postman ở README gốc.

Mốc phần B trước bàn giao: chưa chuyển Consumer hoặc tự sao chép dữ liệu cũ. Schema `processed_stock_orders` ở Inventory dùng `status`; bản Product dùng `deducted/cancelled`. Phải ánh xạ DEDUCTED/RELEASED, giữ ID/snapshot, bổ sung snapshot cho bản cũ thiếu chi tiết từ API Order, đối chiếu số lượng và message đang chờ trước khi bật Consumer Inventory. Không chạy hai Consumer tồn kho ở hai service cùng lúc.

## 9. Mốc bàn giao Consumer và dữ liệu

Đã chuyển và đối chiếu 1 sản phẩm/tổng tồn 20; không có lịch sử cũ trong database nguồn tại thời điểm chuyển. Công cụ offline lưu snapshot, không sửa nguồn Product hoặc purge message, đánh dấu migration cùng transaction. Product đã gỡ Consumer/logic kho; Inventory giữ queue/routing key cũ, chặn khởi động Consumer khi chưa có dấu đối chiếu.

Order dùng RestClient giữ hàng và kiểm tra hủy ở Inventory, phát message sau commit; rollback gọi giải phóng cùng mã đơn. Frontend ghép catalog với tồn Inventory và phân biệt available/onHand. Word V2/hình PNG giữ mốc thiết kế phần A; sơ đồ Mermaid và phần này thể hiện trạng thái triển khai. Chi tiết chạy và đối chiếu ở [inventory-cutover.md](inventory-cutover.md). Customer và sự kiện kết quả kho đã triển khai ở các mốc dưới; outbox còn là giới hạn.

## 10. Tích hợp Customer vào đặt hàng

Client lấy khách hoạt động/địa chỉ của khách từ Customer, xóa lựa chọn địa chỉ khi đổi khách và chặn gửi khi chưa tải/xác minh lựa chọn. Body tạo đơn gồm customerId/addressId, note và items; không gửi giá hoặc tự ghi thông tin người nhận. Order kiểm tra khách hoạt động, đúng ID khách/địa chỉ và chủ sở hữu, lấy snapshot recipientName/phone/addressLine/ward/province trước khi gọi Inventory giữ hàng. Thông tin liên service được kiểm tra giới hạn dữ liệu và timeout, lỗi trả thông báo an toàn.

Order thêm customer_id/address_id nullable cho lịch sử cũ. customerName/phone/address là snapshot người nhận, không tra Customer để dựng lại đơn khi đọc/hủy; cập nhật thông tin khách không thay đổi đơn đã đặt. Chưa có xác thực thật, theo phạm vi Lab05; việc chọn khách là lựa chọn nghiệp vụ của bản lab, không phải cơ chế phân quyền.

## 11. Kết quả xử lý kho về Order

Inventory commit ledger/stock trước, gửi StockResultMessage gồm orderId/operation/result/reason/items qua exchange stock hiện có. Ba routing key stock.deducted, stock.restored, stock.rejected cùng về queue durable hangmobile.order.stock.queue. Inventory đợi publisher confirm và kiểm tra returned message rồi mới ACK command; nếu gửi lỗi, command được broker giao lại và ledger bảo vệ idempotency.

Order kiểm tra snapshot, khóa dòng và lưu trạng thái kho riêng; RELEASED là cuối, phản hồi trừ đến sau hủy không ghi đè trạng thái hoàn. Chỉ giao/hoàn thành khi DEDUCTED. Đơn cũ UNKNOWN cần đối soát, không tự sửa lịch sử. POST /api/orders/{id}/inventory/retry dùng cùng mã đơn; đây là phục hồi thủ công khi command chưa gửi được, chưa phải outbox. Client/Admin tự đọc trạng thái mỗi 5 giây. Chưa có DLQ hay xác thực thật (phạm vi lab).

## 12. Giao diện quản lý Customer và mock user

Admin có route /admin/customers dùng customerService.js gọi CRUD khách và địa chỉ, tìm/lọc/phân trang qua Customer API. Ngừng khách giữ mã tham chiếu; bật lại bằng PUT. Client chọn khách/địa chỉ nghiệp vụ từ API; đổi khách hoặc tải lại xóa lựa chọn trước, hủy request cũ và ngăn phản hồi đến muộn ghi đè dữ liệu mới.

Mock user chỉ nằm tại authService.js, hiển thị username/fullName/role trong Admin để kiểm thử theo Lab05. Không đồng nhất user.id với customerId, không triển khai xác thực/phân quyền thực tế, JWT hay service thứ năm. Frontend tiếp tục dùng cấu trúc thư mục hiện có.

## 13. COD trong Order Service

Đơn mới được khởi tạo COD/UNPAID. Khi SHIPPING và tồn DEDUCTED, Admin ghi nhận đúng tổng tiền snapshot qua POST /api/orders/{id}/payment/cod. Order khóa dòng, xác minh số tiền và trạng thái rồi lưu PAID/paidAmount/paidAt. COMPLETED yêu cầu đã thu đủ COD và đã trừ kho; completedAt ghi một lần. Lặp cùng xác nhận không thay đổi timestamp; sai số tiền bị từ chối. Không phát message trừ/hoàn kho khi thu tiền hoặc hoàn thành.

Hủy trước giao hàng đổi thanh toán COD thành CANCELLED, không thu tiền; chưa xây dựng hoàn tiền/đổi trả. Đơn cũ UNKNOWN phải đối soát riêng. Sơ đồ vẫn 4 service, không có Payment Service. Client chỉ đọc thanh toán, Admin ghi nhận thu tiền; mock Admin chưa phải bảo vệ API. Doanh thu dựa trên đơn PAID + COMPLETED và ngày completedAt.
