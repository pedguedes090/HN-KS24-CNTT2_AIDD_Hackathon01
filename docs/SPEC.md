# ĐẶC TẢ HỆ THỐNG — BookNest (Đề 04, AIDD Hackathon 01)

Trạng thái: chốt trước khi triển khai. Mọi thay đổi hành vi phải cập nhật tệp này trước.

## 1. Bối cảnh và mục tiêu

Ứng dụng nội bộ `booknest-library`: Backend Java 17 + Spring Boot 3 + MySQL 8 (8080), Frontend React 18 + Vite 5 (5173). Đã có: xem sách/thành viên, xem/lọc/tìm phiếu mượn, tạo phiếu đặt giữ (RESERVED, dueDate = borrowDate + 14, chặn thành viên giữ đủ 3 phiếu RESERVED/BORROWED).

Mục tiêu: (1) sửa tìm kiếm theo tên sách; (2) thêm lọc theo thành viên; (3) nhận sách; (4) gia hạn có phạt trễ + lưu lịch sử MySQL; (5) trả sách, phạt trễ, điểm thưởng, báo cáo theo thành viên; (6) phản biện 3 lỗi trong `sample-agent.diff`; (7) tài liệu quy trình + bằng chứng chạy thật + commit sạch.

## 2. Thuật ngữ và hằng số nghiệp vụ

- `TODAY`: ngày hệ thống, đọc từ property `booknest.today` (`.env` → `BOOKNEST_TODAY=2026-12-22`). Không sửa. Không dùng `LocalDate.now()` cho nghiệp vụ.
- Trạng thái phiếu: `RESERVED` (đặt giữ, chưa lấy), `BORROWED` (đang mượn), `RETURNED` (đã trả), `CANCELLED` (đã huỷ). "Phiếu đang giữ" = RESERVED hoặc BORROWED; tối đa 3 phiếu/thành viên.
- Hạn trả: `borrowDate + 14` ngày (khi tạo phiếu).
- `lateDays = max(0, TODAY − dueDate)` (đơn vị ngày).
- `calculateLateFine(dailyFine, price, lateDays)`: nếu `lateDays ≤ 0` → 0; nếu không: `min(price, min(lateDays,3) × dailyFine + max(lateDays−3,0) × 2 × dailyFine)`. Tính bằng `long`, trả `int`.
- Tiền VND nguyên; điểm nguyên, `member.points` không bao giờ âm.

## 3. Yêu cầu 4.1 — Tìm kiếm, lọc thành viên, nhận sách

### 3.1 Tìm kiếm theo tên sách
- `keyword` được `trim()`; nếu rỗng sau trim → bỏ qua điều kiện tìm.
- So khớp không phân biệt hoa/thường (lowercase cả hai phía bằng `Locale.ROOT`), so khớp chứa (`contains`) trên `book.title`.
- Kết hợp được với `status` và `memberId`. Không thay đổi hành vi `status` hiện có: rỗng → không lọc; giá trị không thuộc enum → 400.

### 3.2 Lọc theo thành viên `memberId`
- Tham số query tùy chọn. Vắng mặt (không gửi tham số) → không lọc. Có mặt, kể cả chuỗi rỗng, phải là chuỗi chỉ gồm chữ số (`^[0-9]+$`), parse được thành `long` và `> 0`; nếu không → 400 (ca kiểm E42).
- Có giá trị: phải là chuỗi chỉ gồm chữ số (`^[0-9]+$`), parse được thành `long` và `> 0`; nếu không → 400 `{"error":...}`.
- Thành viên không tồn tại → 404. Dùng được đồng thời với `status` và `keyword`; kết quả vẫn sắp xếp `id` tăng dần.

### 3.3 Nhận sách `POST /api/loans/{id}/pickup`
- Không có body.
- `id` không phải số nguyên → 400; không tìm thấy phiếu → 404.
- Chỉ phiếu `RESERVED` được nhận; trạng thái khác → 409.
- Điều kiện thời gian: `borrowDate ≤ TODAY ≤ borrowDate + 2` (tính cả hai đầu). Ngoài khoảng → 409.
- Thành công: `status = BORROWED`; `borrowDate`, `dueDate` giữ nguyên; không đổi điểm, phạt, gia hạn. Trả `{"loan": loan}`.

## 4. Yêu cầu 4.2 — Gia hạn phiếu mượn có phạt trễ và lưu lịch sử

### 4.1 API `POST /api/loans/{id}/renew`
- Body JSON bắt buộc: `{"extraDays": n}`. `n` phải là số JSON nguyên (`isIntegralNumber`, không phải chuỗi, không phải số thập phân như 2.5 hay 3.0), trong phạm vi int, `1 ≤ n ≤ 7`. Thiếu body, body không phải object, thiếu field, null, sai kiểu, ngoài khoảng → 400.
- Thứ tự kiểm tra: validate `extraDays` (400) → tồn tại phiếu (404) → trạng thái `BORROWED` (409) → `overdueDays ≤ 5` (409) → `renewalCount < 2` (409) → hạn mức ngày (409).
- Hạn mức: `usedDays = Σ renewedDays` của mọi phiếu `BORROWED` của thành viên sở hữu phiếu (bao gồm phiếu hiện tại). Điều kiện hợp lệ: `usedDays + extraDays ≤ 10`. Vượt → 409. Phiếu RETURNED/CANCELLED/RESERVED không tính.
- Hạn trả mới:
  - `overdueDays == 0`: `newDueDate = oldDueDate + extraDays`.
  - `overdueDays ≥ 1`: `newDueDate = TODAY + extraDays`.
- Phạt lần này: `fine = calculateLateFine(book.dailyFine, book.price, overdueDays)` (chưa quá hạn → 0).
- Cập nhật phiếu: `dueDate = newDueDate`, `renewalCount += 1`, `renewedDays += extraDays`, `renewalFine += fine`. Không đổi `status`, `borrowDate`, `lateFine`, điểm.
- Ghi 1 dòng lịch sử vào bảng `renewal_logs`: `loan_id`, `old_due_date` (hạn trả TRƯỚC khi cập nhật), `new_due_date`, `extra_days`, `fine`, `created_at = TODAY`.
- Toàn bộ trong một transaction. Trả `{"loan": loan, "fine": fine, "history": [...]}` với history sắp xếp `id` tăng dần (gồm cả dòng vừa ghi).

### 4.2 Xem lịch sử
- `GET /api/loans/{id}` → 200 `{"loan": loan, "history": [...]}`; không tồn tại → 404.
- Lịch sử nằm trong MySQL nên không mất khi tải lại trang.

### 4.3 Bảng `renewal_logs` (thiết kế)
```sql
CREATE TABLE renewal_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  loan_id BIGINT NOT NULL,
  old_due_date DATE NOT NULL,
  new_due_date DATE NOT NULL,
  extra_days INT NOT NULL,
  fine INT NOT NULL,
  created_at DATE NOT NULL,
  CONSTRAINT fk_renewal_logs_loan FOREIGN KEY (loan_id) REFERENCES loans(id)
);
```
Entity JPA `RenewalLog` ánh xạ bảng này; `spring.jpa.hibernate.ddl-auto=update` bảo đảm bảng được tạo cả khi `init.sql` của giảng viên không chứa nó (sau khi DROP DATABASE).

## 5. Yêu cầu 4.3 — Trả sách, điểm thưởng, báo cáo

### 5.1 API `POST /api/loans/{id}/return`
- Body tùy chọn: `{"condition": "GOOD" | "MINOR_DAMAGE"}`. Không gửi body, body rỗng, hoặc thiếu field `condition` → mặc định `GOOD`. `condition` null/sai kiểu/giá trị khác → 400.
- Thứ tự kiểm tra: validate condition (400) → tồn tại (404) → trạng thái `BORROWED` (409).
- `lateDays = max(0, TODAY − dueDate)`; `lateFine = calculateLateFine(book.dailyFine, book.price, lateDays)`.
- Điểm thưởng (áp dụng cho cả GOOD và MINOR_DAMAGE — xem mục 7):
  - `lateDays == 0`: delta mong muốn +10.
  - `1 ≤ lateDays ≤ 3`: 0.
  - `lateDays ≥ 4`: delta mong muốn −10.
  - `newPoints = max(0, member.points + delta)`; `pointsChange = newPoints − member.points` (ví dụ member 8 điểm, −10 → newPoints 0, pointsChange −8).
- MINOR_DAMAGE: `damageFee = floor(book.price × 20 / 100)` (VND, phép chia nguyên); GOOD: `damageFee = 0`.
- Cập nhật: `status = RETURNED`, `lateFine`, `damageFee`, `pointsChange`, `returnCondition`, `returnedDate = TODAY`; `member.points = newPoints`. Không đổi `dueDate`, `renewalCount`, `renewedDays`, `renewalFine`.
- Transactional. Trả `{"loan": loan}` (loan gồm `status`, `lateFine`, `damageFee`, `pointsChange`, `returnCondition`, `returnedDate`).
- Sau RETURNED: pickup/renew/return đều trả 409 (do kiểm tra trạng thái).

### 5.2 Báo cáo `GET /api/reports/members?from=YYYY-MM-DD&to=YYYY-MM-DD`
- Thiếu `from` hoặc `to`, rỗng, sai định dạng `^\d{4}-\d{2}-\d{2}$`, ngày không có thật (2026-02-30, 2026-13-01), hoặc `from > to` → 400 `{"error":...}`.
- Chỉ lấy phiếu `RETURNED` có `returnedDate` trong khoảng đóng [from, to].
- Gom theo thành viên; mỗi thành viên có ≥ 1 phiếu là một dòng: `memberId`, `fullName`, `returnedCount` (số phiếu đã trả), `lateReturnCount` (số phiếu có `returnedDate > dueDate`), `totalFine = Σ(renewalFine + lateFine)` (KHÔNG cộng `damageFee`).
- Sắp xếp `memberId` tăng dần. Không xếp hạng. Không trả thành viên không có phiếu trong khoảng.
- Response: `{"from": "...", "to": "...", "report": [ {...} ]}`.

## 6. Hợp đồng API đầy đủ

| Method | Path | Body | 200/201 | Lỗi |
|---|---|---|---|---|
| GET | /api/health | – | `{"ok":true,"today":"YYYY-MM-DD"}` | – |
| GET | /api/books | – | `{"books":[...]}` | – |
| GET | /api/members | – | `{"members":[...]}` | – |
| GET | /api/loans?status=&keyword=&memberId= | – | `{"loans":[...]}` | 400, 404 |
| POST | /api/loans | `{"memberId","bookId","borrowDate"}` | 201 `{"loan":...}` | 400, 404, 409 |
| GET | /api/loans/{id} | – | `{"loan":..., "history":[...]}` | 400 (id sai), 404 |
| POST | /api/loans/{id}/pickup | – | `{"loan":...}` | 400, 404, 409 |
| POST | /api/loans/{id}/renew | `{"extraDays":1..7}` | `{"loan":...,"fine":n,"history":[...]}` | 400, 404, 409 |
| POST | /api/loans/{id}/return | `{"condition":...}` (tùy chọn) | `{"loan":...}` | 400, 404, 409 |
| GET | /api/reports/members?from=&to= | – | `{"from","to","report":[...]}` | 400 |

Mọi lỗi trả `{"error": "..."}` (kể cả id sai kiểu trên path, query thiếu tham số bắt buộc → bổ sung handler để không rơi về định dạng mặc định của Spring).

## 7. Quy tắc tự quyết — xử lý trả sách hư hỏng nhẹ (MINOR_DAMAGE)

- **Câu hỏi đề chưa quy định:** Khi thành viên trả sách với tình trạng `MINOR_DAMAGE`, có thu phí sách hỏng không, mức bao nhiêu, có ảnh hưởng điểm thưởng không?
- **Quyết định:**
  1. Có thu phí sách hỏng: `damageFee = floor(price × 20 / 100)` (20% giá sách, làm tròn xuống VND) ghi vào cột `loans.damage_fee`.
  2. Điểm thưởng theo **cùng chính sách trễ như GOOD**: trả không trễ +10; trễ 1–3 ngày 0; trễ ≥ 4 ngày −10 (chốt không âm); hư hỏng nhẹ không làm mất thêm điểm.
  3. `lateFine` vẫn tính theo mục 3, độc lập với `damageFee`; tổng tiền thành viên phải trả khi trả sách = `lateFine + damageFee`.
  4. Báo cáo mục 5.2 chỉ cộng `renewalFine + lateFine`, không cộng `damageFee` (theo đúng đề).
  5. Lưu `return_condition = 'MINOR_DAMAGE'` trên phiếu.
- **Lý do:** 20% là mức phạt hư hỏng nhẹ đủ răn đe mà không phạt quá nặng so với giá sách; công thức đơn giản, xác định duy nhất, dễ kiểm thử và không hardcode theo từng sách; giữ nguyên chính sách điểm để quy tắc ghi nhớ đơn giản, tránh trừ điểm hai lần cho cùng một sự cố.
- **Ca kiểm:** (dữ liệu mẫu, TODAY=2026-12-22) Phiếu #5 (sách #2 "How to Win Friends…", giá 86.000, phạt ngày 3.000, hạn trả 2026-12-24, thành viên 1 đang 40 điểm, BORROWED). Gọi trả sách với `{"condition":"MINOR_DAMAGE"}`: `lateDays = 0`, `lateFine = 0`, `damageFee = 86.000 × 20 / 100 = 17.200`, `pointsChange = +10` (điểm thành viên 50), `returnCondition = MINOR_DAMAGE`, `returnedDate = 2026-12-22`, `status = RETURNED`.
- **Ca kiểm 2 (trễ + hỏng + điểm không âm):** Phiếu #7 (sách #6 giá 45.000, phạt ngày 3.000, hạn 2026-12-15, thành viên 5 đang 8 điểm): `lateDays = 7`, `lateFine = 3×3.000 + 4×6.000 = 33.000` (≤ 45.000), `damageFee = 9.000`, `pointsChange = −8`, điểm còn 0.

## 8. Yêu cầu giao diện (React)

- Giữ nguyên chức năng hiện có: bảng danh sách, lọc trạng thái, tìm tên sách, form tạo phiếu.
- Bộ lọc: thêm `select` chọn thành viên ("Tất cả thành viên" + danh sách); đổi bất kỳ bộ lọc nào cũng gọi lại API với đủ `status`, `keyword`, `memberId`.
- Cột thao tác mỗi dòng: `Nhận sách` (chỉ hiện với RESERVED), `Gia hạn` + ô nhập số ngày (1–7) + `Trả sách` + chọn tình trạng (chỉ hiện với BORROWED), `Lịch sử` (mọi phiếu).
- Gọi API thất bại → banner lỗi màu đỏ; thành công → banner xanh và làm mới danh sách phiếu + thành viên (điểm thay đổi) + báo cáo.
- Khu vực "Lịch sử gia hạn": hiển thị bảng các lần gia hạn của phiếu được chọn (hạn trả cũ, hạn trả mới, số ngày thêm, phạt, ngày thực hiện), lấy từ API nên còn sau khi tải lại trang.
- Khu vực "Báo cáo theo thành viên": hai ô `date` from/to để trống ban đầu (người dùng tự chọn, không hardcode ngày mẫu) + nút Xem báo cáo + bảng (mã, tên, số phiếu đã trả, số phiếu trả trễ, tổng phạt). Form tạo phiếu lấy member/book/today động từ API, không hardcode id/ngày mẫu.
- Không lỗi đỏ trên Console trình duyệt (đã thêm favicon data-URI vào `index.html` để tránh 404 `/favicon.ico`); `npm run build` thành công.

## 9. Phạm vi KHÔNG làm

- Không quản lý số bản còn trong kho / trừ tồn kho.
- Không làm chức năng huỷ phiếu (CANCELLED) mới, không sửa dữ liệu mẫu.
- Không làm đăng nhập/phân quyền, không thêm cổng thanh toán.
- Không thêm thư viện npm/gradle mới, không nâng cấp Spring/React/Java.
- Không sửa `sample-agent.diff`, không sửa `.env`, `BOOKNEST_TODAY`, các tệp cấu hình build (`build.gradle`, `package.json`, `vite.config.js`, `.gitignore`).
- Không đổi các cột/bảng hiện có; chỉ thêm bảng `renewal_logs`.
- Không viết test tự động ngoài phạm vi tối thiểu; kiểm chứng chính bằng chạy thật + `npm run build` + curl + (nếu làm được) kiểm tra giao diện bằng trình duyệt.

## 10. Trường hợp biên (checklist)

| # | Tình huống | Kỳ vọng |
|---|---|---|
| E1 | `keyword=harry` | Khớp phiếu có sách Harry Potter (không phân biệt hoa/thường) |
| E2 | `keyword=  Clean Code  ` | Trim → khớp phiếu sách Clean Code |
| E3 | `keyword=   ` | Không lọc theo keyword |
| E4 | `memberId=abc`, `0`, `-1`, `1.5`, `"` | 400 |
| E5 | `memberId=9999` | 404 |
| E6 | `memberId=3&status=BORROWED&keyword=clean` | Kết quả giao các điều kiện |
| E7 | pickup phiếu #1 (RESERVED, borrowDate=TODAY) | 200 → BORROWED, due giữ 2027-01-05 |
| E8 | pickup phiếu #2 (RESERVED, borrowDate=2026-12-24 > TODAY) | 409 |
| E9 | pickup phiếu #3 (RESERVED, borrowDate=2026-12-18; TODAY=22 > 18+2=20) | 409 |
| E10 | pickup phiếu #5 (BORROWED) | 409 |
| E11 | pickup phiếu #9999 | 404 |
| E12 | renew #5 extraDays=3 | 200, due 2026-12-27, fine 0, renewCount 1 |
| E13 | renew #6 extraDays=7 (due 2026-12-19, trễ 3 ngày, phạt ngày 5.000) | 200, due 2026-12-29, fine 15.000, renewCount 1 |
| E14 | renew #7 extraDays=2 (trễ 7 ngày > 5) | 409 |
| E15 | renew #10 (member 3, #9 đã renewedDays=7) extraDays=3 / 4 | 3 → 200 (tổng 10); 4 → 409 |
| E16 | renew #9 (renewalCount=2) | 409 |
| E17 | renew #1 (RESERVED), #13 (RETURNED), #12 (CANCELLED) | 409 |
| E18 | renew #9999 | 404 |
| E19 | renew extraDays: thiếu, 0, 8, 2.5, "3", null, body rỗng | 400 |
| E20 | return #5 condition GOOD (không trễ) | 200, lateFine 0, pointsChange +10, member 1 = 50 |
| E21 | return #5 condition MINOR_DAMAGE | 200, damageFee 17.200, pointsChange +10, trạng thái RETURNED |
| E22 | return #8 (trễ 22, sách 1) | lateFine = 79.000 (trần giá), member 4 25 → 15, pointsChange −10 |
| E23 | return #7 (trễ 7, member 5 = 8, sách 6) | lateFine 33.000, pointsChange −8, member 5 = 0, damageFee GOOD 0 |
| E24 | return #6 (trễ 3) | lateFine 15.000, pointsChange 0 |
| E25 | return #1 (RESERVED), #13 (RETURNED) | 409 |
| E26 | return #5 condition `BAD`, `good`, 123 | 400 |
| E27 | return #9999 | 404 |
| E28 | sau khi #5 RETURNED: pickup/renew/return lại #5 | 409 |
| E29 | report from=2026-12-01&to=2026-12-21 | 4 dòng sắp xếp 1,2,3,4: member 1 = (1 phiếu, 0 trễ, 0) [phiếu #16 trả 12-12 đúng hạn]; member 2 = (1,1,70.000) [#15]; member 3 = (1,1,56.000) [#17: 16.000 + 40.000]; member 4 = (1,1,10.000) [#14] |
| E30 | report thiếu from/to, 2026-02-30, from>to, định dạng 2026/12/01 | 400 |
| E31 | `GET /api/loans/abc` | 400 `{"error"}` |

| E32 | pickup đúng ngày cuối: phiếu #4 (borrowDate=2026-12-20, TODAY=2026-12-22 = borrowDate+2) | 200 → BORROWED, due giữ 2027-01-03 |
| E33 | report from=to=2026-12-12 | Chỉ member 1: 1 phiếu, 0 trễ, totalFine 0 (không lỗi chia 0) |
| E34 | renew phiếu quá hạn 4 ngày (fixture tạm: #11 due=2026-12-18; sách 4 phạt ngày 8.000, giá 240.000), extraDays=2 | 200, fine = 3×8.000 + 1×16.000 = 40.000; due mới = 2026-12-24 |
| E35 | renew phiếu quá hạn 5 ngày (fixture tạm: #11 due=2026-12-17), extraDays=1 | 200, fine = 3×8.000 + 2×16.000 = 56.000; due mới = 2026-12-23 |
| E36 | renew phiếu quá hạn 6 ngày (fixture tạm: #11 due=2026-12-16), extraDays=1 | 409 |
| E37 | renew cùng phiếu lần 2 thành công (renewalCount 1 → 2) rồi lần 3 | lần 2 → 200; lần 3 → 409 |
| E38 | return không gửi body / body `{}` / `{"condition":"GOOD"}` | mặc định GOOD; 200 |
| E39 | return `{"condition":null}`, body là mảng, body là chuỗi | 400 |
| E40 | return #7 với `{"condition":"MINOR_DAMAGE"}` (ca kiểm 2 mục 7) | lateFine 33.000, damageFee 9.000, pointsChange −8, member5 = 0 |
| E41 | renew extraDays `"abc"`, `true`, `3.0`, `[3]`, body `[]` | 400 |
| E42 | `GET /api/loans?memberId=` (có tham số nhưng rỗng) | 400 (không phải số nguyên dương); vắng hẳn tham số mới là không lọc |
| E43 | `GET /api/loans?memberId=01` | Chấp nhận như 1 (chỉ gồm chữ số, giá trị dương) |
| E44 | Backend khởi động với `init.sql` gốc (không có `renewal_logs`) | Hibernate `ddl-auto=update` tự tạo bảng `renewal_logs`; renew/history vẫn chạy |
| E45 | Tạo phiếu mới thứ 4 của thành viên đang giữ 3 phiếu (RESERVED/BORROWED) | 409 như cũ; tạo phiếu hợp lệ → 201 |
