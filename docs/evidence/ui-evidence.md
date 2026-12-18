# Bằng chứng kiểm tra giao diện thật (React + Vite, trình duyệt Chromium qua CDP)

Môi trường: backend Spring Boot chạy bằng `gradlew.bat bootRun` (cổng 8080), frontend `npm run dev` (cổng 5173), MySQL 8 nạp `database/init.sql` sạch. Thao tác thật trên DOM: gõ phím (dispatch input/change event qua native setter), bấm nút, tải lại trang.

## Kết quả quan sát

| Thao tác UI | Kết quả thật |
|---|---|
| Tìm `harry` trong ô "Tìm theo tên sách" | Bảng còn 6 dòng: id 1, 6, 10, 13, 14, 20 |
| Chọn thành viên 3 | Bảng còn 4 dòng: id 3, 9, 10, 17 |
| Kết hợp thành viên 3 + trạng thái "Đang mượn" | Bảng còn 2 dòng: id 9, 10 (đều "Đang mượn") |
| Bấm "Nhận sách" phiếu #1 | Banner "Đã nhận sách cho phiếu #1"; dòng #1 chuyển trạng thái "Đang mượn"; nút đổi thành Gia hạn / Trả sách / Lịch sử |
| Bấm "Gia hạn" phiếu #5 (mặc định 3 ngày) | Banner "Đã gia hạn phiếu #5 thêm 3 ngày, phạt 0 VND"; hạn trả 2026-12-27; "1 lần / 3 ngày"; khối Lịch sử hiện dòng "1 | 2026-12-24 | 2026-12-27 | 3 | 0 VND | 2026-12-22" |
| Tải lại trang, bấm "Lịch sử" phiếu #5 | Hạn trả vẫn 2026-12-27, "1 lần / 3 ngày", lịch sử vẫn còn dòng như trên (đọc từ MySQL) |
| Chọn tình trạng "Hỏng nhẹ" + bấm "Trả sách" phiếu #5 | Banner "Đã trả phiếu #5: phạt trễ 0 VND, phí hỏng 17.200 VND, điểm +10"; thành viên hiển thị "Nguyen Thu Trang (50 điểm)"; trạng thái "Đã trả" |
| Chọn from=2026-12-01, to=2026-12-21, bấm "Xem báo cáo" | Bảng 4 dòng: 1 | Nguyen Thu Trang | 1 | 0 | 0 VND; 2 | Le Minh Khoa | 1 | 1 | 70.000 VND; 3 | Pham Bao Ngoc | 1 | 1 | 56.000 VND; 4 | Tran Duc Huy | 1 | 1 | 10.000 VND |
| Tải lại trang | Phiếu #5 vẫn "Đã trả", "Nguyen Thu Trang (50 điểm)", "1 lần / 3 ngày" |
| Form tạo phiếu sau khi tải trang | Giá trị mặc định động: member=1, book=1, ngày=2026-12-22 (lấy từ API, không hardcode trong mã) |
| Bấm "Tạo phiếu" | Banner "Đã tạo phiếu mượn #21, hạn trả 2027-01-05"; bảng có dòng #21 trạng thái "Đã đặt" |
| Chọn from=2026-12-01, to=2026-12-21 (chưa bấm nút Xem báo cáo) | Bảng báo cáo tự cập nhật 4 dòng như trên khi đủ hai ngày |
| Console trình duyệt sau tải lại (đã thêm thuộc tính name cho ô nhập) | Chỉ còn 3 dòng debug/info của Vite/React; KHÔNG còn `[error]` và KHÔNG còn `[issue]` cảnh báo form thiếu id/name |

Ghi chú: lỗi 404 `/favicon.ico` ban đầu đã được xử lý bằng `<link rel="icon" href="data:image/svg+xml,...">` trong `frontend/index.html`; sau đó Console không còn lỗi 404.
