# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 04
- **Họ và tên:** Nguyễn Đăng Dương
- **Lớp:** CNTT2
- **Link repository GitHub:** https://github.com/pedguedes090/HN-KS24-CNTT2_AIDD_Hackathon01.git
- **Hệ điều hành:** Windows 11
- **Phiên bản Java, Node.js:** Java runtime 21.0.10, Gradle toolchain JDK 17 (eclipse_adoptium-17), Node.js v24.15.0, MySQL 8.0.46

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

~~~text
- Quy ước dự án cho agent: AGENTS.md (phạm vi được sửa/không được sửa, quy tắc nghiệp vụ bất biến, quy ước mã, hợp đồng API, bắt buộc kiểm chứng, quy tắc commit).
- Đặc tả: docs/SPEC.md
  + Trường hợp biên: mục 10 (E1–E45).
  + Phạm vi không làm: mục 9.
  + Quyết định MINOR_DAMAGE: mục 7 (câu hỏi, quyết định thu 20% giá sách + điểm theo cùng chính sách trễ như GOOD, lý do, 2 ca kiểm #5 và #7).
- Kế hoạch chia việc: docs/PLAN.md (từng bước nhỏ, mỗi bước có cách kiểm chứng và commit).
- Bằng chứng chạy thật: docs/evidence/api-evidence.txt, docs/evidence/ui-evidence.md, docs/evidence/00-original-init-startup.txt; script: docs/evidence/verify-api.ps1.
- Phản biện mã agent: docs/CHALLENGE.md.
- Rà soát chéo bởi subagent: kết quả ghi tại docs/PLAN.md (Bước 1) và đã sửa SPEC/PLAN theo các phát hiện.
~~~

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tìm sách, lọc theo thành viên, nhận sách)

~~~shell
# Nạp database/init.sql sạch, chạy backend: cd backend && .\gradlew.bat bootRun
# Đặt biến môi trường trước khi chạy: $env:BOOKNEST_DB_PASSWORD = "<mật khẩu MySQL như DB_PASSWORD trong .env>" (script không lưu mật khẩu)
# Toàn bộ kịch bản (PowerShell 7+): pwsh -File docs/evidence/verify-api.ps1 (log đầy đủ: docs/evidence/api-evidence.txt)
curl.exe "http://localhost:8080/api/loans?keyword=harry"
curl.exe "http://localhost:8080/api/loans?keyword=%20%20Clean%20Code%20%20"
curl.exe "http://localhost:8080/api/loans?keyword=%20%20%20"
curl.exe "http://localhost:8080/api/loans?memberId=abc"
curl.exe "http://localhost:8080/api/loans?memberId=9999"
curl.exe "http://localhost:8080/api/loans?memberId=3&status=BORROWED&keyword=clean"
curl.exe -X POST "http://localhost:8080/api/loans/2/pickup"
curl.exe -X POST "http://localhost:8080/api/loans/1/pickup"
~~~

~~~text
GET /api/loans?keyword=harry -> HTTP 200, 6 phiếu: id [1, 6, 10, 13, 14, 20] (sách "Harry Potter..." khớp không phân biệt hoa/thường)
GET /api/loans?keyword=%20%20Clean%20Code%20%20 -> HTTP 200, 3 phiếu: id [2, 9, 15] (đã bỏ khoảng trắng hai đầu)
GET /api/loans?keyword=%20%20%20 -> HTTP 200, 20 phiếu (keyword toàn khoảng trắng coi như không tìm)
GET /api/loans?memberId=abc -> HTTP 400 {"error":"memberId must be a positive whole number"}
GET /api/loans?memberId=0 -> HTTP 400 {"error":"memberId must be a positive whole number"}
GET /api/loans?memberId=-1 -> HTTP 400 {"error":"memberId must be a positive whole number"}
GET /api/loans?memberId=1.5 -> HTTP 400 {"error":"memberId must be a positive whole number"}
GET /api/loans?memberId=9999 -> HTTP 404 {"error":"Member not found"}
GET /api/loans?memberId= -> HTTP 400 {"error":"memberId must be a positive whole number"} (có tham số nhưng rỗng: không phải số nguyên dương)
GET /api/loans?memberId=01 -> HTTP 200, các phiếu của thành viên 1
GET /api/loans?memberId=3&status=BORROWED&keyword=clean -> HTTP 200, 1 phiếu: id 9
POST /api/loans/2/pickup -> HTTP 409 {"error":"Pick-up is only allowed from borrowDate to borrowDate + 2 days"} (hẹn 2026-12-24, hôm nay 2026-12-22)
POST /api/loans/3/pickup -> HTTP 409 {"error":"Pick-up is only allowed from borrowDate to borrowDate + 2 days"} (hẹn 2026-12-18, hết hạn giữ 2026-12-20)
POST /api/loans/5/pickup -> HTTP 409 {"error":"Only RESERVED loans can be picked up"} (đang BORROWED)
POST /api/loans/9999/pickup -> HTTP 404 {"error":"Loan not found"}
POST /api/loans/abc/pickup -> HTTP 400 {"error":"Invalid value for parameter 'id'"}
POST /api/loans/1/pickup -> HTTP 200 {"loan":{"id":1,...,"borrowDate":"2026-12-22","dueDate":"2027-01-05","status":"BORROWED",...}} (ngày mượn/hạn trả giữ nguyên)
POST /api/loans/4/pickup -> HTTP 200 {"loan":{"id":4,...,"borrowDate":"2026-12-20","dueDate":"2027-01-03","status":"BORROWED",...}} (đúng ngày cuối borrowDate+2)
~~~

Giao diện (log: docs/evidence/ui-evidence.md): gõ "harry" → bảng còn 6 dòng (1, 6, 10, 13, 14, 20); chọn thành viên 3 → 4 dòng (3, 9, 10, 17); kết hợp thành viên 3 + "Đang mượn" → 2 dòng (9, 10); bấm "Nhận sách" phiếu #1 → banner "Đã nhận sách cho phiếu #1", trạng thái đổi thành "Đang mượn".

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

~~~shell
curl.exe -X POST "http://localhost:8080/api/loans/5/renew" -H "Content-Type: application/json" -d "{\"extraDays\":3}"
curl.exe -X POST "http://localhost:8080/api/loans/6/renew" -H "Content-Type: application/json" -d "{\"extraDays\":7}"
curl.exe "http://localhost:8080/api/loans/6"
curl.exe -X POST "http://localhost:8080/api/loans/10/renew" -H "Content-Type: application/json" -d "{\"extraDays\":4}"
curl.exe -X POST "http://localhost:8080/api/loans/10/renew" -H "Content-Type: application/json" -d "{\"extraDays\":3}"
# Lịch sử trong MySQL (trước khi nạp lại DB):
# mysql -u root -p booknest_db -e "SELECT id, loan_id, old_due_date, new_due_date, extra_days, fine, created_at FROM renewal_logs ORDER BY id"
~~~

~~~text
POST /api/loans/5/renew {"extraDays":3} -> HTTP 200 {"fine":0, loan: {dueDate:"2026-12-27", renewalCount:1, renewedDays:3, renewalFine:0}, history:[{id:1, loanId:5, oldDueDate:"2026-12-24", newDueDate:"2026-12-27", extraDays:3, fine:0, createdAt:"2026-12-22"}]}
POST /api/loans/5/renew {"extraDays":2} -> HTTP 200 {"fine":0, loan: {dueDate:"2026-12-29", renewalCount:2, renewedDays:5}, history:[... 2 dòng ...]}
POST /api/loans/5/renew {"extraDays":1} -> HTTP 409 {"error":"Maximum renewal limit (2) reached"} (lần thứ 3 bị chặn)
POST /api/loans/6/renew {"extraDays":7} -> HTTP 200 {"fine":15000, loan: {dueDate:"2026-12-29", renewalCount:1, renewedDays:7, renewalFine:15000}, history:[{id:3, loanId:6, oldDueDate:"2026-12-19", newDueDate:"2026-12-29", extraDays:7, fine:15000, createdAt:"2026-12-22"}]}
GET /api/loans/6 -> HTTP 200 cùng loan ở trên + history oldDueDate "2026-12-19" → newDueDate "2026-12-29" (lưu trong MySQL, không mất khi tải lại)
SELECT ... FROM renewal_logs:
  1  5  2026-12-24  2026-12-27  3  0      2026-12-22
  2  5  2026-12-27  2026-12-29  2  0      2026-12-22
  3  6  2026-12-19  2026-12-29  7  15000  2026-12-22
POST /api/loans/7/renew {"extraDays":2} -> HTTP 409 {"error":"Loan is more than 5 days overdue; return the book instead"} (quá hạn 7 ngày)
POST /api/loans/9/renew {"extraDays":1} -> HTTP 409 {"error":"Maximum renewal limit (2) reached"} (đã 2 lần)
POST /api/loans/10/renew {"extraDays":4} -> HTTP 409 {"error":"Member renewal quota (10 days on BORROWED loans) exceeded"} (7 + 4 = 11)
POST /api/loans/10/renew {"extraDays":3} -> HTTP 200 {"fine":0, loan: {dueDate:"2026-12-29", renewalCount:1, renewedDays:3}, history:[{oldDueDate:"2026-12-26", newDueDate:"2026-12-29", extraDays:3, fine:0}]} (tổng thành viên 3 = 7 + 3 = 10 ngày, hợp lệ)
POST /api/loans/19/renew {"extraDays":1} -> HTTP 409 {"error":"Only BORROWED loans can be renewed"} (RESERVED)
POST /api/loans/12/renew {"extraDays":1} -> HTTP 409 {"error":"Only BORROWED loans can be renewed"} (CANCELLED)
POST /api/loans/13/renew {"extraDays":1} -> HTTP 409 {"error":"Only BORROWED loans can be renewed"} (RETURNED)
POST /api/loans/9999/renew {"extraDays":1} -> HTTP 404 {"error":"Loan not found"}
GET /api/loans/abc -> HTTP 400 {"error":"Invalid value for parameter 'id'"}
POST /api/loans/6/renew (thiếu body) / {} / 0 / 8 / 2.5 / "3" / "abc" / true / 3.0 / [] / [3] -> HTTP 400 {"error":"extraDays must be a whole number from 1 to 7"}
# Biên quá hạn 4/5/6 ngày (fixture tạm: sửa due_date phiếu #11, sách 4 phạt ngày 8000, giá 240000):
due_date 2026-12-18 (trễ 4) + extraDays 2 -> HTTP 200, fine 40000, dueDate 2026-12-24
due_date 2026-12-17 (trễ 5) + extraDays 1 -> HTTP 200, fine 56000, dueDate 2026-12-23
due_date 2026-12-16 (trễ 6) + extraDays 1 -> HTTP 409 {"error":"Loan is more than 5 days overdue; return the book instead"}
~~~

Giao diện: bấm "Gia hạn" phiếu #5 (mặc định 3 ngày) → banner "Đã gia hạn phiếu #5 thêm 3 ngày, phạt 0 VND", hạn trả 2026-12-27, cột Gia hạn "1 lần / 3 ngày", khối Lịch sử hiện "1 | 2026-12-24 | 2026-12-27 | 3 | 0 VND | 2026-12-22"; tải lại trang, bấm "Lịch sử" → dòng lịch sử vẫn còn.

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả sách và báo cáo)

~~~shell
curl.exe -X POST "http://localhost:8080/api/loans/5/return"
curl.exe -X POST "http://localhost:8080/api/loans/7/return" -H "Content-Type: application/json" -d "{\"condition\":\"MINOR_DAMAGE\"}"
curl.exe -X POST "http://localhost:8080/api/loans/8/return" -H "Content-Type: application/json" -d "{\"condition\":\"GOOD\"}"
curl.exe "http://localhost:8080/api/reports/members?from=2026-12-01&to=2026-12-21"
curl.exe "http://localhost:8080/api/reports/members?from=2026-12-01&to=2026-02-30"
~~~

~~~text
POST /api/loans/5/return (không body -> mặc định GOOD, không trễ) -> HTTP 200 {"loan":{id:5, member.points:50, dueDate:"2026-12-29", status:"RETURNED", renewalCount:2, renewedDays:5, renewalFine:0, lateFine:0, damageFee:0, pointsChange:10, returnCondition:"GOOD", returnedDate:"2026-12-22"}}
POST /api/loans/5/pickup (sau RETURNED) -> HTTP 409 {"error":"Only RESERVED loans can be picked up"}
POST /api/loans/5/renew {"extraDays":1} (sau RETURNED) -> HTTP 409 {"error":"Only BORROWED loans can be renewed"}
POST /api/loans/5/return {"condition":"GOOD"} (sau RETURNED) -> HTTP 409 {"error":"Only BORROWED loans can be returned"}
POST /api/loans/6/return {} -> HTTP 200, returnCondition "GOOD", lateFine 0, pointsChange +10 (member 2: 15 -> 25)
POST /api/loans/7/return {"condition":"MINOR_DAMAGE"} (trễ 7 ngày, sách 6 giá 45000, phạt ngày 3000) -> HTTP 200 {"loan":{id:7, member.points:0, status:"RETURNED", lateFine:33000, damageFee:9000, pointsChange:-8, returnCondition:"MINOR_DAMAGE", returnedDate:"2026-12-22"}}
POST /api/loans/8/return {"condition":"GOOD"} (trễ 22 ngày, sách 1 giá 79000) -> HTTP 200 {"loan":{id:8, member.points:15, status:"RETURNED", lateFine:79000, damageFee:0, pointsChange:-10, returnCondition:"GOOD", returnedDate:"2026-12-22"}} (phạt chạm trần giá sách, member 4: 25 -> 15)
# Fixture tạm: UPDATE loans SET due_date='2026-12-20' WHERE id=20; (trễ 2 ngày)
POST /api/loans/20/return {"condition":"GOOD"} -> HTTP 200 {"loan":{id:20, lateFine:10000, damageFee:0, pointsChange:0, member.points:0, returnCondition:"GOOD", returnedDate:"2026-12-22"}} (trễ 1–3 ngày không cộng/trừ điểm)
POST /api/loans/4/return {"condition":"MINOR_DAMAGE"} (không trễ, sách 4 giá 240000) -> HTTP 200 {"loan":{id:4, member.points:25, lateFine:0, damageFee:48000, pointsChange:10, returnCondition:"MINOR_DAMAGE", returnedDate:"2026-12-22"}}
POST /api/loans/10/return {"condition":"BAD"} / {"condition":"good"} / {"condition":123} / {"condition":null} / "GOOD" / [] -> HTTP 400 {"error":"condition must be GOOD or MINOR_DAMAGE"}
POST /api/loans/2/return (RESERVED) -> HTTP 409 {"error":"Only BORROWED loans can be returned"}
POST /api/loans/12/return (CANCELLED) -> HTTP 409 {"error":"Only BORROWED loans can be returned"}
POST /api/loans/13/return (RETURNED) -> HTTP 409 {"error":"Only BORROWED loans can be returned"}
POST /api/loans/9999/return -> HTTP 404 {"error":"Loan not found"}
# Sau các ca trên, SELECT id, full_name, points FROM members:
  1 Nguyen Thu Trang 50 | 2 Le Minh Khoa 25 | 3 Pham Bao Ngoc 5 | 4 Tran Duc Huy 25 | 5 Vo Thanh Tam 0
GET /api/reports/members?from=2026-12-01&to=2026-12-21 -> HTTP 200 {"from":"2026-12-01","to":"2026-12-21","report":[
  {"memberId":1,"fullName":"Nguyen Thu Trang","returnedCount":1,"lateReturnCount":0,"totalFine":0},
  {"memberId":2,"fullName":"Le Minh Khoa","returnedCount":1,"lateReturnCount":1,"totalFine":70000},
  {"memberId":3,"fullName":"Pham Bao Ngoc","returnedCount":1,"lateReturnCount":1,"totalFine":56000},
  {"memberId":4,"fullName":"Tran Duc Huy","returnedCount":1,"lateReturnCount":1,"totalFine":10000}]}
GET /api/reports/members?from=2026-12-12&to=2026-12-12 -> HTTP 200 {"from":"2026-12-12","to":"2026-12-12","report":[{"memberId":1,"fullName":"Nguyen Thu Trang","returnedCount":1,"lateReturnCount":0,"totalFine":0}]} (biên from = to, tính cả hai đầu)
GET /api/reports/members?from=2026-12-22&to=2026-12-22 -> HTTP 200 {"report":[{memberId:1,returnedCount:1,lateReturnCount:0,totalFine:0},{memberId:2,returnedCount:1,lateReturnCount:0,totalFine:15000},{memberId:4,returnedCount:2,lateReturnCount:1,totalFine:79000},{memberId:5,returnedCount:2,lateReturnCount:2,totalFine:43000}]} (không cộng damageFee 48000 của phiếu #4)
GET /api/reports/members?from=2026-12-01 (thiếu to) -> HTTP 400 {"error":"to must be a valid YYYY-MM-DD date"}
GET /api/reports/members?from=2026-12-01&to= -> HTTP 400 {"error":"to must be a valid YYYY-MM-DD date"}
GET /api/reports/members?from=2026-02-30&to=2026-03-01 -> HTTP 400 {"error":"from is not a valid calendar date"}
GET /api/reports/members?from=2026-12-21&to=2026-12-01 -> HTTP 400 {"error":"from must not be after to"}
GET /api/reports/members?from=2026/12/01&to=2026/12/21 -> HTTP 400 {"error":"from must be a valid YYYY-MM-DD date"}
~~~

Giao diện: chọn hỏng nhẹ + bấm "Trả sách" phiếu #5 → banner "Đã trả phiếu #5: phạt trễ 0 VND, phí hỏng 17.200 VND, điểm +10", thành viên hiển thị 50 điểm, trạng thái "Đã trả"; chọn from=2026-12-01, to=2026-12-21, bấm "Xem báo cáo" → bảng 4 dòng đúng như trên (1 | 1 | 0 | 0 VND; 2 | 1 | 1 | 70.000 VND; 3 | 1 | 1 | 56.000 VND; 4 | 1 | 1 | 10.000 VND). Tải lại trang dữ liệu vẫn còn.

---

## 5. Phản biện mã agent – mục 4.4 (sample-agent.diff)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | Trong renewLoan (LoanService.java của diff): sau "Loan loan = findLoan(loanId);" không có kiểm tra trạng thái, mã đi thẳng vào tính overdueDays. | Mọi phiếu RESERVED/RETURNED/CANCELLED đều gia hạn được. Ví dụ phiếu #1 đang RESERVED (dueDate 2027-01-05): POST /api/loans/1/renew {"extraDays":3} trả 200, đổi dueDate thành 2027-01-08, renewalCount=1, renewedDays=3 và ghi lịch sử; đáng lẽ 409. Phiếu #12 (CANCELLED, dueDate 2026-12-29, chưa quá hạn) cũng bị gia hạn lại: POST /api/loans/12/renew {"extraDays":1} trả 200, dueDate thành 2026-12-30 thay vì 409. | Thêm ngay sau findLoan: "if (loan.getStatus() != LoanStatus.BORROWED) throw new ApiException(HttpStatus.CONFLICT, \"Only BORROWED loans can be renewed\");" |
| 2 | Trong renewLoan: "if (usedDays + extraDays >= MEMBER_RENEWAL_DAY_QUOTA) throw ... 409". | Chặn nhầm tổng đúng bằng 10 ngày. Ví dụ thành viên 3 có phiếu #9 BORROWED renewedDays=7; phiếu #10 renew {"extraDays":3} cho usedDays 7 + 3 = 10, đề cho phép (đề ghi phiếu #10 thêm tối đa 3 ngày) nhưng mã trả 409 vì "10 >= 10". | Đổi điều kiện thành "if (usedDays + extraDays > MEMBER_RENEWAL_DAY_QUOTA)". |
| 3 | Trong renewLoan: gọi "loan.setDueDate(newDueDate); ... loanRepository.save(loan);" rồi mới tạo RenewalLog và gán "log.setOldDueDate(loan.getDueDate()); log.setNewDueDate(newDueDate);". | Vì loan.dueDate đã bị ghi đè, oldDueDate luôn bằng newDueDate; lịch sử mất hạn trả cũ. Ví dụ phiếu #5 due 2026-12-24 gia hạn 3 ngày → hạn mới 2026-12-27, bản ghi đúng phải là old 2026-12-24 / new 2026-12-27 nhưng mã ghi 2026-12-27 / 2026-12-27. Phiếu #6: đúng 2026-12-19 → 2026-12-29 nhưng mã ghi 2026-12-29 / 2026-12-29. | Lưu "LocalDate oldDueDate = loan.getDueDate();" TRƯỚC khi setDueDate, rồi "log.setOldDueDate(oldDueDate); log.setNewDueDate(newDueDate);". |

Chi tiết hơn: docs/CHALLENGE.md.

---

## 6. Git, phạm vi sửa và build (mục 4.5)

~~~text
$ git log --oneline   (snapshot tại commit d8690d8; các commit sau chỉ đồng bộ tài liệu trong docs/PLAN.md và submission.md, không đổi mã nguồn)
d8690d8 docs: remove hardcoded DB password from evidence script and sync audit findings
dba5251 fix(web): ignore stale filter responses, auto-load report, add field names
cfbed9f fix(api): reject empty memberId filter with 400
3b07481 docs: fill student name, class and repository link in submission.md
1b05625 docs: clarify git summary snapshot note in submission.md
0883bc8 docs: record real run evidence, critique and final plan status
ad1e736 docs: add review corrections, evidence logs and critique of sample-agent.diff
074b9c9 fix(web): remove favicon 404 and make filter updates race-free
1f17483 fix(api): accept renew and return requests without body or Content-Type
2430644 feat(frontend): add member filter, pickup, renewal, return, history and report UI
d4f5748 feat(backend): implement search, member filter, pickup, renewal history, return and member report
52bca44 docs: add project conventions, specification and implementation plan
bf5715e chore: import starter-kit (baseline, unmodified)

$ git diff --stat bf5715e d8690d8 -- . ":(exclude)submission.md"
 AGENTS.md                                          |  68 +++++
 .../com/booknest/controller/LoanController.java    |  69 ++++-
 .../com/booknest/controller/ReportController.java  |  25 ++
 .../java/com/booknest/dto/MemberReportRow.java     |  28 ++
 .../booknest/exception/GlobalExceptionHandler.java |   6 +
 .../main/java/com/booknest/model/RenewalLog.java   |  51 ++++
 .../com/booknest/repository/LoanRepository.java    |   5 +
 .../booknest/repository/RenewalLogRepository.java  |   9 +
 .../java/com/booknest/service/LoanService.java     | 182 ++++++++++++-
 booknest-library/database/init.sql                 |  12 +
 booknest-library/frontend/index.html               |   1 +
 booknest-library/frontend/src/App.jsx              | 301 +++++++++++++++++++--
 booknest-library/frontend/src/api/loansApi.js      |  36 ++-
 booknest-library/frontend/src/styles.css           |   4 +
 docs/CHALLENGE.md                                  |  86 ++++++
 docs/PLAN.md                                       |  89 ++++++
 docs/SPEC.md                                       | 194 +++++++++++++
 docs/evidence/00-original-init-startup.txt         |   6 +
 docs/evidence/api-evidence.txt                     | 116 ++++++++
 docs/evidence/ui-evidence.md                       |  23 ++
 docs/evidence/verify-api.ps1                       | 150 ++++++++++
 21 files changed, 1430 insertions(+), 31 deletions(-)
# (chính submission.md được cộng thêm khi so với baseline; xem git diff --stat bf5715e HEAD)

$ git status --short
(không có dòng nào — working tree sạch sau commit cuối)

$ cd frontend && npm run build
> booknest-frontend@1.0.0 build
> vite build
vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.69 kB │ gzip:  0.46 kB
dist/assets/index-C88gKp4o.css    1.18 kB │ gzip:  0.55 kB
dist/assets/index-BnaLRPNG.js   152.34 kB │ gzip: 48.82 kB
✓ built in 804ms

$ cd backend && .\gradlew.bat compileJava
BUILD SUCCESSFUL in 3s

# Kiểm tra không commit bí mật/thư mục build:
$ git ls-files | Select-String -Pattern "^\.env$|^booknest-library/\.env$|node_modules|backend/build/|backend/\.gradle/|frontend/dist/"
(không có kết quả)
$ git check-ignore -v booknest-library/.env booknest-library/backend/build booknest-library/frontend/node_modules
booknest-library/.gitignore:1:.env	booknest-library/.env
booknest-library/.gitignore:4:backend/build/	booknest-library/backend/build
booknest-library/.gitignore:6:frontend/node_modules/	booknest-library/frontend/node_modules
$ git grep -n "DbPassword = " -- docs/evidence/verify-api.ps1
docs/evidence/verify-api.ps1:8:  [string]$DbPassword = $env:BOOKNEST_DB_PASSWORD
(quét toàn bộ commit của nhánh sau khi purge: không còn mật khẩu MySQL hardcode; script đọc mật khẩu từ biến môi trường BOOKNEST_DB_PASSWORD)
~~~

**Nhận xét phạm vi sửa:** các tệp bị sửa chỉ nằm trong backend/src (Java), frontend/src + index.html (chỉ thêm link favicon), database/init.sql (chỉ thêm bảng renewal_logs) và tài liệu (AGENTS.md, docs/**, submission.md). Không sửa sample-agent.diff, .env, .env.example, build.gradle, package.json, vite.config.js, gradlew; không có tệp nào ngoài phạm vi mục 1 của AGENTS.md.

**Ghi chú bổ sung (sau rà soát độc lập lần 2):** đã bỏ mật khẩu MySQL hardcode khỏi `docs/evidence/verify-api.ps1` (đọc từ biến môi trường `BOOKNEST_DB_PASSWORD`, purge khỏi lịch sử git, force-push), đổi `memberId=` rỗng → 400, thay ví dụ #13 bằng #12 trong bảng phản biện, đồng bộ SPEC/PLAN với log thực tế, thêm thuộc tính name cho ô nhập và tự tải báo cáo khi đủ hai ngày (Console không còn `[error]`/`[issue]`).

**Ghi chú bổ sung:** đã chạy backend với bản init.sql gốc của starter-kit (không có bảng renewal_logs): Hibernate ddl-auto=update tự tạo bảng, POST /api/loans/5/renew vẫn trả 200 (docs/evidence/00-original-init-startup.txt). Regression: POST /api/loans tạo mới 201, phiếu thứ 3 trong hạn mức 201, phiếu vượt giới hạn 3 → 409; lọc status=RETURNED vẫn đúng.
