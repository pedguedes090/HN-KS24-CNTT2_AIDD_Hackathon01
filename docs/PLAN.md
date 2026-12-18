# KẾ HOẠCH TRIỂN KHAI — BookNest (Đề 04)

Nguyên tắc: chia việc thành bước nhỏ, mỗi bước có thay đổi tối thiểu + cách kiểm chứng chạy thật + commit riêng. Không làm bước sau khi bước trước chưa kiểm chứng.

## Bước 0 — Baseline (đã xong)

- `git init` tại thư mục gốc `starter-kit/`; commit đầu tiên `chore: import starter-kit (baseline, unmodified)` chứa đúng starter-kit gốc, KHÔNG có `.env`.
- Cách kiểm: `git show --stat HEAD`, `git ls-files | findstr .env` chỉ thấy `.env.example`.

## Bước 1 — Tài liệu trước khi giao việc (`docs`, `AGENTS.md`)

- Viết `AGENTS.md` (quy ước dự án kiểm chứng được), `docs/SPEC.md` (đặc tả + biên + phạm vi không làm + quyết định MINOR_DAMAGE), `docs/PLAN.md` (tệp này).
- Nhờ subagent kiểm tra chéo: đối chiếu từng gạch đầu dòng của đề PDF với SPEC/PLAN, tìm điểm thiếu/mâu thuẫn; sửa tài liệu nếu có. Kết quả rà soát read-only: (a) sửa E29 báo cáo phải có 4 dòng gồm member 1 trả đúng hạn tổng phạt 0; (b) kiểm tra GET #6 + SELECT renewal_logs NGAY SAU khi renew #6, trước lần nạp lại DB; (c) Bước 2 chỉ test `POST /api/loans/abc/pickup` → 400, ca `GET /api/loans/abc` chuyển sang Bước 3; (d) không tạo `scripts/`, để script kiểm chứng trong `docs/evidence/`; (e) bỏ hardcode ngày/id mẫu ở UI (form lấy today/member/book động, ô báo cáo để trống); (f) bổ sung biên quá hạn 4–6 ngày, gia hạn lần 2/3, pickup ngày cuối, return không body, report biên from=to, MINOR_DAMAGE kèm trễ, extraDays "abc"/3.0/boolean, memberId rỗng; (g) test thêm với `init.sql` gốc không có bảng renewal_logs + regression tạo phiếu/giới hạn 3 phiếu; (h) pickup có `@Transactional`; (i) chốt quy ước `memberId=` rỗng = không lọc.
- Commit `docs: add project conventions, specification and implementation plan`.
- Cách kiểm: đọc lại 3 tệp; đối chiếu checklist mục 10 của SPEC; subagent xác nhận không thiếu yêu cầu.

## Bước 2 — 4.1: Sửa tìm kiếm + lọc `memberId` + nhận sách

Thay đổi:
- `LoanRepository`: không cần thêm method mới cho bước này.
- `LoanService.listLoans(status, keyword, memberId)`: trim + lowercase keyword; validate `memberId` (rỗng→bỏ lọc, không phải chữ số dương→400, không tồn tại→404); lọc kết hợp.
- `LoanService.pickUpLoan(id)`: `@Transactional`; tìm phiếu (404), chỉ RESERVED (409), cửa sổ `borrowDate..borrowDate+2` (409), lưu BORROWED giữ nguyên ngày.
- `LoanController`: thêm param `memberId`, thêm `POST /{id}/pickup`; `GlobalExceptionHandler`: thêm handler type mismatch để id không phải số trả 400 `{"error"}`.
- Frontend: `loansApi.js` thêm `memberId` vào query + hàm `pickUpLoan`; `App.jsx` thêm select thành viên + nút "Nhận sách"; refresh sau khi bấm.

Kiểm chứng:
1. `cd booknest-library/backend; .\gradlew.bat compileJava`.
2. Nạp `init.sql`; chạy `bootRun`.
3. curl: `keyword=harry`, `keyword=  Clean Code  `, `keyword=   `, `memberId=abc|0|-1|1.5` (400), `memberId=9999` (404), `memberId=` rỗng (không lọc), `memberId=01` (=1), kết hợp `memberId=3&status=BORROWED&keyword=clean`, pickup #1 (200), #2 (409), #3 (409), #4 (200 — đúng ngày cuối borrowDate+2), #5 (409), #9999 (404), `POST /api/loans/abc/pickup` (400).
4. `npm run build` trong `frontend/` sạch.
- Commit: `feat(loans): fix keyword search, add member filter and pickup`.

## Bước 3 — 4.2: Gia hạn + phạt trễ + bảng `renewal_logs` + lịch sử

Thay đổi:
- `model/RenewalLog.java`, `repository/RenewalLogRepository.java` (`findByLoanIdOrderByIdAsc`).
- `init.sql`: thêm `CREATE TABLE renewal_logs ...` (chỉ thêm bảng, không sửa dữ liệu mẫu; file bắt đầu bằng DROP DATABASE nên không cần IF NOT EXISTS).
- `LoanRepository`: `findByMemberIdAndStatus(memberId, status)`.
- `LoanService`: `calculateLateFine` (static, dùng chung), `getLoanDetail`, `renewLoan` (validate extraDays 400 → 404 → BORROWED 409 → quá hạn >5 409 → renewalCount≥2 409 → quota >10 409; hạn mới; phạt; cập nhật; ghi log với oldDueDate CŨ; trả loan+fine+history; `@Transactional`).
- `LoanController`: `GET /{id}`, `POST /{id}/renew` parse JSON chặt (`isIntegralNumber && canConvertToInt`); body thiếu → extraDays null → 400.
- Frontend: API `fetchLoanDetail`, `renewLoan`; UI ô số ngày + nút "Gia hạn", nút "Lịch sử" + bảng lịch sử; refresh phiếu/thành viên/lịch sử sau khi gia hạn.

Kiểm chứng:
1. compileJava.
2. Nạp lại `init.sql`, chạy backend; xác nhận bảng `renewal_logs` tồn tại (`SHOW TABLES`/`DESCRIBE`).
3. curl: #5 extraDays=3 (due 12-27, fine 0); #6 extraDays=7 (due 12-29, fine 15000) → NGAY SAU gọi `GET /api/loans/6` + `SELECT * FROM renewal_logs` TRƯỚC lần nạp lại DB để xác nhận history `oldDueDate=2026-12-19`, `newDueDate=2026-12-29`, `fine=15000`; #7 (409 quá hạn 7); #9 (409 renewalCount 2); #10 extraDays=4 (409 vượt quota), (sau khi nạp lại) #10 extraDays=3 (200, tổng 10); #1/#12/#13 (409); #9999 (404); `GET /api/loans/abc` (400); extraDays thiếu/0/8/2.5/"3"/"abc"/true/3.0/[]/body rỗng (400); chuỗi renew #5 hai lần thành công (count 1→2) rồi lần 3 (409); fixture tạm sửa due_date #6 thành 12-18 / 12-17 / 12-16 để test quá hạn 4 / 5 (200, phạt đúng) / 6 ngày (409);
4. `npm run build`.
- Commit: `feat(renewal): add renewal with late fine, quota rules and MySQL history`.

## Bước 4 — 4.3: Trả sách + điểm thưởng + MINOR_DAMAGE + báo cáo

Thay đổi:
- `dto/MemberReportRow.java` (memberId, fullName, returnedCount, lateReturnCount, totalFine).
- `LoanRepository`: `findByStatusAndReturnedDateBetweenOrderByMemberIdAsc`.
- `LoanService`: `returnLoan(id, condition)` (validate condition 400 → 404 → BORROWED 409; lateFine; điểm theo trễ, chốt 0, pointsChange thực; damageFee 20% nếu MINOR_DAMAGE; cập nhật phiếu + member; `@Transactional`); `memberReport(from,to)` (validate ngày chặt, from≤to, gom theo memberId, tổng phạt renewal+late, sort tăng dần).
- `ReportController`: `GET /api/reports/members` (`@RequestParam(required=false) String from,to` để tự validate trả 400 `{"error"}`).
- `GlobalExceptionHandler`: bổ sung `MissingServletRequestParameterException`/type mismatch nếu cần.
- Frontend: API `returnLoan`, `fetchReport`; UI chọn tình trạng + nút "Trả sách"; khu vực báo cáo from/to + bảng.

Kiểm chứng:
1. compileJava.
2. Nạp `init.sql` + chạy backend.
3. curl: #5 GOOD (pointsChange +10, member1 50, lateFine 0); nạp lại → #5 không body (mặc định GOOD), nạp lại → #5 `{}` (GOOD), nạp lại → #5 MINOR_DAMAGE (damageFee 17200, points +10, returned); `{"condition":null}` → 400; nạp lại → #8 (lateFine 79000 trần, member4 25→15, pointsChange −10); #7 (lateFine 33000, member5 8→0, pointsChange −8, damageFee 0); nạp lại → #7 MINOR_DAMAGE (lateFine 33000, damageFee 9000, pointsChange −8); #6 trả GOOD sau khi đã gia hạn (hạn mới 2026-12-29): lateFine 0, renewalFine 15000, pointsChange +10; #1/#13 (409); #9999 (404); condition BAD/good/123 (400); sau RETURNED gọi lại pickup/renew/return (409); báo cáo 2026-12-01..2026-12-21 → 4 dòng: member 1 (1,0,0), member 2 (1,1,70000), member 3 (1,1,56000), member 4 (1,1,10000); báo cáo from=to=2026-12-12 → chỉ member 1 (1,0,0); thiếu ngày/sai định dạng/2026-02-30/from>to (400).
4. `npm run build`.
- Commit: `feat(returns): add return processing, reward points, damage rule and member report`.

## Bước 5 — 4.4: Phản biện `sample-agent.diff`

- Đọc lại diff, chỉ ra đúng 3 lỗi (mỗi lỗi: đoạn mã, hậu quả + ví dụ dữ liệu mẫu, cách sửa).
- Đối chiếu với `docs/SPEC.md` mục 3–4 để chắc chắn 3 lỗi thuộc quy tắc nghiệp vụ.
- Điền bảng mục 5 `submission.md` và `docs/CHALLENGE.md` (bản chi tiết).
- Commit `docs: criticise three defects in sample-agent.diff`.

## Bước 6 — Bằng chứng, submission, kiểm tra cuối

- Tạo `docs/evidence/verify-api.ps1` (không tạo `scripts/`) nạp DB sạch + gọi curl + ghi log thật vào `docs/evidence/*.txt`; dán đầu vào + kết quả thật vào các mục 2–4 `submission.md`. Script chạy bằng `pwsh` 7+, mật khẩu MySQL lấy từ biến môi trường `BOOKNEST_DB_PASSWORD`, không lưu trong repo.
- Kiểm chứng bổ sung: chạy backend với `init.sql` gốc (tạm thời bỏ phần CREATE renewal_logs) để xác nhận Hibernate tự tạo bảng; regression `POST /api/loans` tạo phiếu + chặn phiếu thứ 4 + lọc status; tạo phiếu trên UI, kiểm tra Console không lỗi đỏ.
- Chạy `npm run build` ghi output; `git status`; `git log --oneline`; `git diff --stat <baseline> HEAD`.
- Kiểm tra giao diện bằng trình duyệt (nếu chạy được dev server): nhận sách, gia hạn, xem lịch sử, trả sách, báo cáo, tải lại trang dữ liệu còn.
- Điền mục 1 và 6 `submission.md`, ghi chú phạm vi sửa.
- Commit cuối `docs: record real run evidence and git/build summary`; `git status` phải sạch; `.env`, `backend/build`, `.gradle`, `node_modules` không bị track.

## Trạng thái thực hiện (cập nhật sau khi hoàn tất)

- Bước 0–6: HOÀN TẤT. Mọi ca kiểm chứng ở trên đã chạy thật; log ở `docs/evidence/api-evidence.txt`, `docs/evidence/ui-evidence.md`, `docs/evidence/00-original-init-startup.txt`. Kết quả điền trong `submission.md`.
- Commit thực tế: baseline `bf5715e` (starter-kit gốc) → `52bca44` docs → `d4f5748` backend (4.1 + 4.2 + 4.3) → `2430644` frontend (4.1–4.3 UI) → `1f17483` fix API body-less → `074b9c9` fix favicon + filter race → `ad1e736` docs (review fixes, bằng chứng, phản biện) → `0883bc8` → `1b05625` → `3b07481` (điền submission) → `cfbed9f` (memberId rỗng 400) → `dba5251` (web sequence/report/field names) → `d8690d8` (bỏ mật khẩu hardcode, đồng bộ tài liệu). Lịch sử đã purge mật khẩu bằng filter-branch nên các hash cũ 18a8c6e/cf345ab/1958199/ba5660b được thay bằng ad1e736/0883bc8/1b05625/3b07481; commit sau d8690d8 chỉ đồng bộ hash trong tài liệu. Các bước code được gộp thành 3 commit tiến độ (backend, frontend, fixes) thay vì 1 commit/bước nhỏ vì các bước 4.1–4.3 dùng chung `LoanService`, `App.jsx`, `loansApi.js`.
- Khác biệt so với kế hoạch ban đầu (đã cập nhật SPEC/AGENTS tương ứng): (1) thêm `frontend/index.html` chỉ với thẻ favicon để Console không còn lỗi đỏ 404; (2) `LoanController` đọc body thô bằng `ObjectMapper` cho renew/return để POST không body/không Content-Type vẫn trả 400/200 đúng quy tắc thay vì 415; (3) `App.jsx` dùng `useEffect` theo dõi `filters` kèm sequence guard `useRef` để bỏ response cũ khi đổi bộ lọc nhanh; (4) form tạo phiếu và ô báo cáo không hardcode ngày/id mẫu.
- Kiểm chứng bổ sung: backend khởi động với `init.sql` gốc không có `renewal_logs` → Hibernate tự tạo bảng và renew #5 trả 200; regression tạo phiếu (201/201/409 khi vượt 3 phiếu), lọc `status=RETURNED`; UI tạo phiếu #21 thành công, Console không có mục `[error]`.
- Sau rà soát độc lập (subagent lần 2): bỏ mật khẩu MySQL hardcode khỏi `docs/evidence/verify-api.ps1` (đọc từ biến môi trường `BOOKNEST_DB_PASSWORD`; đã purge khỏi lịch sử git và force-push); `memberId=` rỗng trả 400; thay ví dụ phiếu #13 bằng #12 (CANCELLED) trong phản biện; đồng bộ mô tả E34–E36 (fixture #11, phạt 40.000/56.000), kỳ vọng #6 khi trả (lateFine 0, renewalFine 15000, pointsChange +10), câu lệnh `CREATE TABLE`; hướng dẫn chạy script bằng `pwsh`.
