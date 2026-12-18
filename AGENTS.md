# AGENTS.md — Quy ước dự án BookNest (đọc trước khi sửa bất kỳ tệp nào)

Tài liệu này là ràng buộc cho mọi agent/coding assistant làm việc trên repository này.
Đặc tả chi tiết: `docs/SPEC.md`. Kế hoạch từng bước: `docs/PLAN.md`. Quyết định tự chọn: mục 7 của `docs/SPEC.md`.

## 1. Phạm vi được phép sửa

- `booknest-library/backend/src/main/java/com/booknest/**`: thêm/sửa controller, service, repository, model, DTO, exception handler.
- `booknest-library/frontend/src/**`: `App.jsx`, `api/loansApi.js`, `styles.css`. Không thêm thư viện npm mới.
- `booknest-library/frontend/index.html`: chỉ được thêm thẻ `<link rel="icon" ...>` để loại bỏ lỗi đỏ 404 favicon trên Console.
- `booknest-library/database/init.sql`: chỉ được THÊM bảng `renewal_logs` (không sửa dữ liệu mẫu, không sửa bảng `books`/`members`/`loans`).
- `submission.md`: điền bằng chứng, bảng phản biện, kết quả git/build.
- `docs/**`: tài liệu này, đặc tả, kế hoạch, bằng chứng.

## 2. KHÔNG được sửa

- `sample-agent.diff` (đề cấm sửa).
- `booknest-library/.env` và `BOOKNEST_TODAY=2026-12-22` (đề cấm sửa giá trị này).
- `booknest-library/.gitignore`, `.env.example`, `build.gradle`, `settings.gradle`, `gradle/**`, `gradlew*`, `frontend/package*.json`, `frontend/vite.config.js`.
- Tên bảng/cột đã có trong `database/init.sql` (`books`, `members`, `loans`).

## 3. Hợp đồng nghiệp vụ bất biến (không được "tối ưu" khác đi)

- `TODAY` = `booknest.today` (đọc từ `BOOKNEST_TODAY`), hiện tại 2026-12-22. Mọi tính toán ngày dùng `LoanService.getToday()`, KHÔNG dùng `LocalDate.now()`.
- Phạt trễ: trễ 1–3 ngày mỗi ngày 1× `dailyFine`; từ ngày thứ 4 mỗi ngày 2× `dailyFine`; trần mỗi lần tính = `book.price`. Trễ ≤ 0 → 0.
- Mỗi thành viên tối đa 3 phiếu RESERVED/BORROWED (logic cũ trong `createLoan`, không được phá).
- Lọc `memberId`: vắng mặt (không gửi tham số) → không lọc; có mặt, kể cả chuỗi rỗng, phải là chuỗi chữ số biểu diễn số nguyên dương, ngược lại → 400; không tồn tại → 404.
- Nhận sách: chỉ RESERVED, `borrowDate ≤ TODAY ≤ borrowDate + 2`; giữ nguyên `borrowDate`, `dueDate`.
- Gia hạn: chỉ BORROWED; `extraDays` số nguyên JSON 1..7; quá hạn ≤ 5 ngày; `renewalCount < 2`; tổng `renewedDays` các phiếu BORROWED của thành viên + `extraDays` ≤ 10 (bằng 10 là hợp lệ); hạn mới = (chưa quá hạn ? `dueDate` : TODAY) + `extraDays`; phạt tính trên số ngày đã quá hạn; lưu lịch sử với hạn trả CŨ.
- Trả sách: chỉ BORROWED; condition mặc định GOOD, hoặc MINOR_DAMAGE, khác → 400; `lateFine` theo công thức; điểm GOOD: trễ 0 → +10, trễ 1–3 → 0, trễ ≥ 4 → −10 nhưng `member.points` không âm và `pointsChange` phản ánh mức thực trừ; lưu `returnedDate = TODAY`.
- MINOR_DAMAGE: theo quyết định ở mục 7 `docs/SPEC.md` (`damageFee = price * 20 / 100`, điểm theo cùng chính sách trễ như GOOD, báo cáo KHÔNG cộng `damageFee`).
- Báo cáo: `from`/`to` bắt buộc, `YYYY-MM-DD` thật, `from ≤ to`, lấy phiếu RETURNED có `returnedDate` trong [from, to], gom theo thành viên, sắp xếp `memberId` tăng dần, `totalFine = sum(renewalFine + lateFine)`.
- Lỗi: body `{"error":"..."}`; 400 dữ liệu sai, 404 không tồn tại, 409 vi phạm trạng thái/quy tắc. Thứ tự kiểm tra: validate dữ liệu vào (400) → tìm phiếu (404) → trạng thái/quy tắc (409).
- Tiền/điểm là số nguyên; dùng `long` trung gian khi nhân để tránh tràn số nguyên.

## 4. Quy ước mã

- Java: package `com.booknest.*`, giữ style hiện có (2 spaces, getter/setter thủ công, không Lombok). Tên lớp/biến/phương thức/bảng/cột tiếng Anh có nghĩa.
- Không hardcode id sách/thành viên/phiếu, ngày, giá, phạt, điểm của dữ liệu mẫu. Dữ liệu mẫu chỉ dùng trong kiểm thử.
- Service ném `new ApiException(HttpStatus.X, "message")`; không tự trả ResponseEntity trong service.
- Thao tác thay đổi trạng thái loan phải `@Transactional`.
- Không đổi response hiện có của `GET /api/books`, `GET /api/members`, `GET /api/health`, `POST /api/loans`; `GET /api/loans` vẫn trả `{"loans":[...]}` và sắp xếp id tăng dần.
- Frontend: React 18 hàm, giữ `fetch` API hiện có trong `src/api/loansApi.js`; lỗi API hiển thị qua banner; không dùng thư viện ngoài.

## 5. Hợp đồng API (đầy đủ ở `docs/SPEC.md` mục 6)

| Method | Path | Kết quả |
|---|---|---|
| GET | `/api/loans?status=&keyword=&memberId=` | `{"loans":[...]}` |
| GET | `/api/loans/{id}` | `{"loan":..., "history":[...]}` |
| POST | `/api/loans/{id}/pickup` | `{"loan":...}` |
| POST | `/api/loans/{id}/renew` body `{"extraDays":n}` | `{"loan":..., "fine":n, "history":[...]}` |
| POST | `/api/loans/{id}/return` body `{"condition":"GOOD"|"MINOR_DAMAGE"}` (có thể không gửi) | `{"loan":...}` |
| GET | `/api/reports/members?from=&to=` | `{"from":...,"to":...,"report":[...]}` |

## 6. Bắt buộc kiểm chứng sau mỗi thay đổi

- Backend: `cd booknest-library/backend && .\gradlew.bat compileJava` (Windows) không lỗi.
- Chạy thật: nạp `database/init.sql` → `cd backend && .\gradlew.bat bootRun` → gọi API bằng `curl.exe`, ghi lại mã HTTP + body thật. Không tuyên bố "đã chạy" nếu chưa có output.
- Frontend: `cd frontend && npm install && npm run build` không lỗi.
- Script `docs/evidence/verify-api.ps1` chạy bằng PowerShell 7 (`pwsh`), lấy mật khẩu MySQL từ biến môi trường `BOOKNEST_DB_PASSWORD` (không lưu bí mật trong repo).
- Kết thúc: `git status` phải sạch sau commit; không commit `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`.
- Bằng chứng trong `submission.md` phải là output thật, không phải mô tả của agent.

## 7. Commit

- Đã có commit gốc `starter-kit` nguyên bản; không amend/rebase commit gốc.
- Mỗi bước trong `docs/PLAN.md` xong phải được ghi nhận trong commit; các bước dùng chung tệp có thể gộp thành commit theo lớp (backend / frontend / docs) miễn có ≥ 3 commit tiến độ sau baseline. Không amend/rebase commit gốc.
