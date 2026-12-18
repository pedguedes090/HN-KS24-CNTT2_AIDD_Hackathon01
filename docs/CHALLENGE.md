# Phản biện mã agent — `sample-agent.diff` (mục 4.4)

Đoạn mã agent viết cho mục 4.1 và 4.2 có đúng **3 lỗi nghiệp vụ**. Dưới đây là phân tích chi tiết; bản điền bảng nằm ở mục 5 của `submission.md`.

## Lỗi 1 — `renewLoan` không kiểm tra trạng thái `BORROWED`

**Đoạn mã lỗi** (LoanService.java trong diff, đầu hàm `renewLoan`):

```java
  public Map<String, Object> renewLoan(Long loanId, Integer extraDays) {
    if (extraDays == null || extraDays < 1 || extraDays > MAX_EXTRA_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "extraDays must be a whole number from 1 to 7");
    }
    Loan loan = findLoan(loanId);
    LocalDate today = getToday();
    LocalDate oldDueDate = loan.getDueDate();
    long overdueDays = Math.max(ChronoUnit.DAYS.between(oldDueDate, today), 0);
    ...
```

Không có dòng nào kiểm tra `loan.getStatus() != LoanStatus.BORROWED`.

**Hậu quả khi chạy thật:** mọi phiếu RESERVED / RETURNED / CANCELLED đều gia hạn được, trái quy tắc "chỉ gia hạn được phiếu BORROWED" (mục 4.2) và trái yêu cầu "sau RETURNED, gia hạn phiếu đó → 409" (mục 4.3).

Ví dụ dữ liệu mẫu: phiếu #1 là RESERVED (sách 3, thành viên 1, dueDate 2027-01-05, renewalCount 0, renewedDays 0). Gọi `POST /api/loans/1/renew` với `{"extraDays":3}`: `overdueDays = 0`, `renewalCount = 0 < 2`, `usedDays = 0`, `0 + 3 ≤ 10` nên mã này cho 200, đặt `dueDate = 2027-01-08`, `renewalCount = 1`, `renewedDays = 3` và ghi một dòng lịch sử — đáng lẽ phải là 409. Tương tự phiếu #12 (CANCELLED, thành viên 2, dueDate 2026-12-29, chưa quá hạn) cũng bị gia hạn lại: gọi `POST /api/loans/12/renew` với `{"extraDays":1}` thì mã trả 200, đổi dueDate thành 2026-12-30 và ghi lịch sử — đáng lẽ 409.

**Cách sửa đúng:** sau `findLoan(loanId)`, trước khi tính quá hạn, thêm:

```java
    if (loan.getStatus() != LoanStatus.BORROWED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be renewed");
    }
```

## Lỗi 2 — Hạn mức 10 ngày dùng `>=` thay vì `>`

**Đoạn mã lỗi:**

```java
    if (usedDays + extraDays >= MEMBER_RENEWAL_DAY_QUOTA) {
      throw new ApiException(HttpStatus.CONFLICT, "Member renewal quota (10 days on BORROWED loans) exceeded");
    }
```

**Hậu quả khi chạy thật:** chặn cả trường hợp tổng **đúng bằng 10 ngày**, trong khi quy tắc là "Tổng không vượt quá 10 ngày" (≤ 10 hợp lệ). Chỉ tổng từ 11 trở lên mới được 409.

Ví dụ dữ liệu mẫu: thành viên 3 có phiếu #9 BORROWED, `renewedDays = 7`, và phiếu #10 BORROWED, `renewedDays = 0`. Gọi `POST /api/loans/10/renew` với `{"extraDays":3}`: `usedDays = 7`, `7 + 3 = 10`. Đề ghi rõ phiếu #10 chỉ thêm được tối đa 3 ngày nên ca này phải 200 (dueDate 2026-12-26 → 2026-12-29), nhưng mã này thấy `10 >= 10` nên trả 409 — chặn nhầm một gia hạn hợp lệ.

**Cách sửa đúng:** đổi thành `if (usedDays + extraDays > MEMBER_RENEWAL_DAY_QUOTA)`.

## Lỗi 3 — Ghi `oldDueDate` của lịch sử sau khi đã cập nhật `dueDate`

**Đoạn mã lỗi:**

```java
    loan.setDueDate(newDueDate);
    loan.setRenewalCount(loan.getRenewalCount() + 1);
    loan.setRenewedDays(loan.getRenewedDays() + extraDays);
    loan.setRenewalFine(loan.getRenewalFine() + fine);
    Loan saved = loanRepository.save(loan);

    RenewalLog log = new RenewalLog();
    log.setLoanId(loanId);
    log.setOldDueDate(loan.getDueDate());
    log.setNewDueDate(newDueDate);
```

**Hậu quả khi chạy thật:** `loan.setDueDate(newDueDate)` đã chạy trước khi đọc `loan.getDueDate()`, nên `oldDueDate` trong bảng `renewal_logs` (và trong `history` trả về) luôn bằng `newDueDate`, mất hạn trả cũ — lịch sử gia hạn sai dữ liệu, không đối chiếu được.

Ví dụ dữ liệu mẫu: phiếu #5 dueDate 2026-12-24, gia hạn `extraDays = 3` → hạn mới 2026-12-27. Bản ghi lịch sử đúng phải là `oldDueDate = 2026-12-24`, `newDueDate = 2026-12-27`; mã này ghi `oldDueDate = 2026-12-27`, `newDueDate = 2026-12-27`. Tương tự phiếu #6 gia hạn 7 ngày: đúng là 2026-12-19 → 2026-12-29 nhưng mã ghi 2026-12-29 → 2026-12-29.

**Cách sửa đúng:** lưu hạn cũ trước khi cập nhật:

```java
    LocalDate oldDueDate = loan.getDueDate();
    LocalDate newDueDate = (overdueDays > 0 ? today : oldDueDate).plusDays(extraDays);
    ...
    loan.setDueDate(newDueDate);
    ...
    log.setOldDueDate(oldDueDate);
    log.setNewDueDate(newDueDate);
```

## Đối chiếu với mã đã nộp

Cả 3 lỗi đều không xuất hiện trong `LoanService.java` của bài nộp: `renewLoan` kiểm tra `loan.getStatus() != LoanStatus.BORROWED` (409), hạn mức dùng `usedDays + extraDays > MEMBER_RENEWAL_DAY_LIMIT` và `oldDueDate` được lưu trước `loan.setDueDate`. Bằng chứng chạy thật tương ứng ở `docs/evidence/api-evidence.txt` (các ca `renew #1/#12/#13 → 409`, `#10 extraDays=3 → 200`, và lịch sử #6 `oldDueDate=2026-12-19`).
