# Lab05 – Hướng dẫn tự kiểm thử từ mục F

## File sử dụng

| File trong docs | Phạm vi |
|---|---|
| ProductService.postman_collection.json | 32 request: danh mục, thương hiệu, sản phẩm, ảnh; CRUD, validation và bảo vệ liên kết |
| CustomerService.postman_collection.json | 18 request: khách, tìm/lọc, địa chỉ, validation, ngừng hoạt động/bật lại |
| InventoryService.postman_collection.json | Collection có sẵn: tồn kho và giữ/trừ/hoàn; cần chọn ID dữ liệu thử |
| OrderCustomer.postman_collection.json | Collection có sẵn: Customer → Order và COD; cần chọn ID dữ liệu thử |
| NguyenThiThuHang_2124110115.xlsx | Ghi kết quả vào CRUD, Technical, Business |

Hai collection Product/Customer đã được kiểm tra JSON, biến và script; đã gửi đủ 50 request HTTP và kiểm tra 67 assertion trên H2 bằng runner Node vm giới hạn. Chưa chạy bằng Postman Desktop; khi tự chạy lại, ghi đúng kết quả quan sát. Minh chứng ở lab05-system-test.md và lab05-test-results.json.

## 1. Import và chạy Product/Customer

1. Bật đủ 4 backend, frontend và các database/RabbitMQ như README.
2. Postman → Import → Files → chọn hai collection mới trong docs.
3. Chọn **No Environment** để tránh biến cũ ghi đè collection variables.
4. Chạy **Product CRUD** trước. Có thể mở từng request và Send theo thứ tự, hoặc chọn collection → Run, giữ nguyên thứ tự, **1 iteration**. Không chạy song song.
5. Request đầu tạo mã `MANUAL-<timestamp>`, xóa ID cũ trong collection. Request thêm lấy ID từ response; các request sau dùng ID đó. Nếu request tạo dữ liệu thất bại, dừng và khắc phục trước khi chạy tiếp.
6. Xem **Test Results** và response từng request. 400/404/409 ở request kiểm thử lỗi là đúng nếu trùng mã HTTP ghi trong tên test.
7. Product dọn theo thứ tự ảnh → sản phẩm → danh mục/thương hiệu. Không dùng sản phẩm của collection này để tạo kho/đơn vì cuối lượt nó sẽ bị xóa.
8. Chạy **Customer CRUD** tương tự. Cuối lượt địa chỉ thử được xóa, khách thử được ngừng hoạt động; bản ghi khách vẫn còn để giữ lịch sử.

Giữ nguyên các biến ID do collection tạo. Không thay bằng ID sản phẩm/khách đang vận hành. Nếu dừng giữa lượt, dùng nhãn MANUAL để nhận diện dữ liệu thử còn lại; không xóa bản ghi không xác định được nguồn.

## 2. Ghi sheet CRUD

Tại các dòng Danh mục, Thương hiệu, Sản phẩm, Ảnh sản phẩm, Khách hàng, Địa chỉ giao hàng:

- Ghi Đạt từng cột sau khi đã quan sát response và test đúng kỳ vọng.
- Không đạt nếu thực tế khác mong đợi; ghi mã HTTP, thao tác và lỗi.
- Chưa kiểm thử cho mục chưa chạy. Không áp dụng cho chức năng không có, ví dụ tìm kiếm riêng danh mục/ảnh/địa chỉ.
- Cột Minh chứng: ngày thử, tên collection/request, ID thử, HTTP và kết quả thực tế. Có thể chụp màn hình Postman Test Results.
- Cột Lỗi/Góp ý: ghi khác biệt, kể cả API đạt nhưng giao diện lỗi.
- Không nhập đè cột Kết quả có công thức; Ctrl+S sau mỗi nhóm.

API đạt chưa chứng minh giao diện đạt. Mở Admin và tự thử thêm/sửa/xóa, F5 kiểm tra lưu dữ liệu, tìm kiếm nơi có hỗ trợ. Ảnh phải kiểm tra hiển thị trên Client riêng. Ghi rõ API hay UI trong minh chứng.

## 3. Tự thử kho và quy trình đặt/hủy/COD

Tạo sản phẩm **TEST-F-BUSINESS**, giá 100.000đ, khách/địa chỉ thử riêng; ghi lại ID. Product quantity để 0; tạo onHand=10 tại Inventory. Không dùng sản phẩm vừa bị Product CRUD dọn.

Import hai collection có sẵn; chọn đúng biến URL, productId, customerId và addressId của dữ liệu thử trước khi gửi. Không Run toàn bộ mù quáng: Inventory có request quản lý reservation riêng, Order có nhánh hủy/COD; chúng không phải một chuỗi có thể áp dụng tùy ý lên cùng một đơn. Không dùng reservation orderId tự đặt trùng ID đơn thật.

| Phép thử | Mong đợi |
|---|---|
| Đặt 2 máy | 201, tổng 200.000đ; kho 10 → 8, Order DEDUCTED sau message |
| Hủy trước SHIPPING | CANCELLED/RELEASED; kho 8 → 10 |
| Tạo đơn mới 1 máy | Tổng 100.000đ; kho còn 9 |
| CONFIRMED → SHIPPING | Chỉ giao khi kho đã DEDUCTED |
| Hoàn thành trước khi thu tiền | Bị chặn |
| Thu COD sai tiền | Bị chặn, không thành PAID |
| Thu đúng 100.000đ, hoàn thành | PAID/COMPLETED, có paidAt/completedAt |
| Gửi lại thu cùng tiền/hoàn thành | Không đổi thời điểm, không trừ kho thêm |
| Hủy/xóa đơn hoàn thành | Bị chặn |
| Đặt vượt tồn hiện có | Bị chặn, không thay đổi tồn |

Ghi sheet Business và dòng Đơn hàng/Tồn kho ở CRUD. Đối chiếu Client/Admin với API. Đơn thử hoàn thành có ảnh hưởng doanh thu; ghi rõ phần doanh thu thử. Đơn native thử #4/#5 từ phiên trước vẫn nằm trong lịch sử, #5 trị giá 19.990.000đ; không nhầm với đơn vừa tự tạo.

## 4. Technical

Kiểm tra khởi động, kết nối database, giao diện nhận dữ liệu, RabbitMQ, mock Admin và phản hồi lỗi. Dừng Customer bằng Ctrl+C, thử đặt đơn riêng để kiểm tra báo lỗi; bật Customer lại.

Consumer kết quả: dừng Order, chạy `./mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--app.stock.results-consumer.enabled=false"`, tạo đơn thử. Kết quả chờ ở `hangmobile.order.stock.queue`, Order chưa nhận DEDUCTED. Dừng Order và chạy lại bình thường, tải lại đơn để xem kết quả được nhận. Không purge queue.

Tự chạy script riêng cho các tình huống kỹ thuật bổ sung, gồm message trùng: `python database/test_system_lab05.py` từ thư mục gốc. Script dùng H2/vhost riêng, cần classpath đã build theo lab05-system-test.md. `test_native_lab05.py` dùng database thật và tạo thêm đơn thử, chỉ chạy khi bạn muốn kiểm thử native lại. Ghi đúng môi trường vào minh chứng. Scheduler chưa triển khai: Không áp dụng.

## 5. Sau F: G và H

F hoàn tất khi bạn đã ghi kết quả thực tế, sửa lỗi cần thiết và thử lại. Kiểm tra git status/diff, chỉ add các file cần bàn giao; commit và push cùng lúc theo từng giai đoạn. Không đưa .env, target, node_modules hoặc tmp lên GitHub.

G: kiểm thử project của bạn trong nhóm, dùng ba sheet như trên và lưu theo mẫu `HoTenKhongDau_MSSV_HoTenSinhVienKiemTra.xlsx`. Tên file và kết quả phải theo project thực tế; chưa có project/bạn được kiểm tra thì chưa điền kết quả. Gửi kết quả cho bạn đó, không sao chép kết quả của project mình.

H: rà soát README ngắn gọn, cập nhật Word phân tích thiết kế và nộp Excel tự kiểm thử/kiểm tra chéo, Postman Collection theo nơi GV yêu cầu; commit/push phần tài liệu sau khi hoàn tất.

Bản Excel trong docs đã được đồng bộ với bản bàn giao `outputs/lab05-fgh/NguyenThiThuHang_2124110115.xlsx`. Hai bản cùng nội dung; chỉ nộp một bản trong gói tài liệu.
