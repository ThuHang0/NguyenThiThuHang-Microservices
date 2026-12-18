# Bàn giao Lab05 – Nguyễn Thị Thu Hằng – 2124110115

## Trạng thái thực tế

- F: hoàn thiện Excel tự kiểm thử với 3 sheet CRUD, Technical, Business. Có 75 test backend, 2 test frontend, 4 test migration và lint/build đạt; 18 kiểm tra E2E H2, 12 kiểm tra database thật; 50 request HTTP/67 assertion từ collection mới đạt. Phạm vi và ngày chạy tại báo cáo/JSON, không coi tất cả được chạy lại trong phiên đóng gói.
- G: chưa thực hiện; chưa có project sinh viên khác để kiểm tra. Không có file Excel kiểm tra chéo, không thay kết quả của project mình vào mục này.
- H: README, Word V2, Excel và các collection đã chuẩn bị. Chưa commit/push và chưa nộp qua link GV.

## Gói tài liệu

`outputs/lab05-fgh/NguyenThiThuHang_2124110115_TaiLieuLab05.zip` chứa đúng một Excel cuối, Word V2, README, 4 Postman Collection và các báo cáo/hướng dẫn kiểm thử. Không có .env thật, mật khẩu, thư mục target/node_modules/tmp hoặc dữ liệu database. Đây là gói tài liệu, mã nguồn ở repository GitHub.

Bản Excel cuối có tên `NguyenThiThuHang_2124110115.xlsx`. Nếu bản trong docs đang bị khóa, dùng bản trong outputs/lab05-fgh hoặc bản trong ZIP. Đối chiếu manifest.txt trong ZIP để biết file đã đóng gói.

## Dữ liệu thử còn giữ

Native: đơn #4 đã hủy, #5 đã thu COD và hoàn thành. #5 cộng 19.990.000đ tiền thử vào doanh thu dashboard. Sản phẩm/khách/kho thử đã ngừng hoạt động; không dùng các đơn này như doanh thu thật. Không sửa hai đơn có trước phiên thử.

## Các bước sinh viên còn thực hiện

1. Nếu thực hiện G: cung cấp project sinh viên khác và thông tin người được kiểm tra; kiểm thử thật, ghi Excel kiểm tra chéo đúng tên theo Lab05. Nếu không thực hiện, giữ trạng thái G chưa hoàn thành.
2. Xem thay đổi và tự commit/push (theo yêu cầu đã thống nhất):

```powershell
cd D:\LTW3\NguyenThiThuHang-Microservices
git status
git diff --check
git diff --stat
git add .gitignore README.md backend/customer-service/src/main/java/com/example/customer_service/repository/CustomerRepository.java database/test_system_lab05.py database/test_native_lab05.py docs/ outputs/lab05-fgh/
git diff --cached --stat
git commit -m "Lab05: hoàn thiện kiểm thử và tài liệu bàn giao"
git push origin main
```

3. Kiểm tra GitHub có đúng file và commit mới. .gitignore đã loại Office lock `~$*`, .env, target và node_modules.
4. Nộp Word, Excel tự kiểm thử, Excel kiểm tra chéo nếu đã thực hiện, Postman Collection theo link giảng viên. Hiện chưa có link đó trong cuộc trò chuyện.

Không đánh dấu toàn bộ Lab05 đã hoàn thành khi G hoặc phần nộp bài còn thiếu. Scheduler là phần khuyến khích nên Không áp dụng; không cần bổ sung Auth Service/JWT hoặc Mobile để thay cho G.
