package com.booknest.service;

import com.booknest.dto.CreateLoanRequest;
import com.booknest.dto.MemberReportRow;
import com.booknest.exception.ApiException;
import com.booknest.model.Book;
import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import com.booknest.model.Member;
import com.booknest.model.RenewalLog;
import com.booknest.repository.BookRepository;
import com.booknest.repository.LoanRepository;
import com.booknest.repository.MemberRepository;
import com.booknest.repository.RenewalLogRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanService {
  public static final int LOAN_DAYS = 14;
  public static final int MAX_ACTIVE_LOANS = 3;
  public static final int HOLD_DAYS = 2;
  public static final int MAX_RENEWAL_COUNT = 2;
  public static final int MAX_EXTRA_DAYS = 7;
  public static final int MAX_OVERDUE_DAYS_TO_RENEW = 5;
  public static final int MEMBER_RENEWAL_DAY_LIMIT = 10;
  public static final int SINGLE_RATE_LATE_DAYS = 3;
  private static final List<LoanStatus> ACTIVE_STATUSES = List.of(LoanStatus.RESERVED, LoanStatus.BORROWED);

  private final LoanRepository loanRepository;
  private final BookRepository bookRepository;
  private final MemberRepository memberRepository;
  private final RenewalLogRepository renewalLogRepository;
  private final String configuredToday;

  public LoanService(
      LoanRepository loanRepository,
      BookRepository bookRepository,
      MemberRepository memberRepository,
      RenewalLogRepository renewalLogRepository,
      @Value("${booknest.today:2026-12-22}") String configuredToday) {
    this.loanRepository = loanRepository;
    this.bookRepository = bookRepository;
    this.memberRepository = memberRepository;
    this.renewalLogRepository = renewalLogRepository;
    this.configuredToday = configuredToday;
  }

  /** Late days 1-3 cost 1x dailyFine, from day 4 each day costs 2x; one calculation is capped at the book price. */
  public static int calculateLateFine(int dailyFine, int bookPrice, long lateDays) {
    if (lateDays <= 0) {
      return 0;
    }
    long singleRateDays = Math.min(lateDays, SINGLE_RATE_LATE_DAYS);
    long doubleRateDays = Math.max(lateDays - SINGLE_RATE_LATE_DAYS, 0);
    long rawFine = singleRateDays * dailyFine + doubleRateDays * 2L * dailyFine;
    return (int) Math.min(rawFine, bookPrice);
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<Book> listBooks() {
    return bookRepository.findAllByOrderByIdAsc();
  }

  public List<Member> listMembers() {
    return memberRepository.findAllByOrderByIdAsc();
  }

  public List<Loan> listLoans(String statusFilter, String keywordFilter, String memberIdFilter) {
    LoanStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = LoanStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    Long memberId = null;
    if (memberIdFilter != null && !memberIdFilter.isEmpty()) {
      if (!memberIdFilter.matches("^[0-9]+$")) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "memberId must be a positive whole number");
      }
      try {
        memberId = Long.parseLong(memberIdFilter);
      } catch (NumberFormatException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "memberId must be a positive whole number");
      }
      if (memberId <= 0) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "memberId must be a positive whole number");
      }
      if (!memberRepository.existsById(memberId)) {
        throw new ApiException(HttpStatus.NOT_FOUND, "Member not found");
      }
    }
    String keyword = keywordFilter == null ? "" : keywordFilter.trim().toLowerCase(Locale.ROOT);

    List<Loan> loans = loanRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final LoanStatus targetStatus = status;
      loans = loans.stream().filter(l -> l.getStatus() == targetStatus).toList();
    }
    if (!keyword.isEmpty()) {
      loans = loans.stream()
          .filter(l -> l.getBook().getTitle().toLowerCase(Locale.ROOT).contains(keyword))
          .toList();
    }
    if (memberId != null) {
      final Long targetMemberId = memberId;
      loans = loans.stream().filter(l -> l.getMember().getId().equals(targetMemberId)).toList();
    }
    return loans;
  }

  private Loan findLoan(Long loanId) {
    return loanRepository.findById(loanId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Loan not found"));
  }

  @Transactional
  public Loan pickUpLoan(Long loanId) {
    Loan loan = findLoan(loanId);
    if (loan.getStatus() != LoanStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED loans can be picked up");
    }
    LocalDate today = getToday();
    LocalDate lastHoldDay = loan.getBorrowDate().plusDays(HOLD_DAYS);
    if (today.isBefore(loan.getBorrowDate()) || today.isAfter(lastHoldDay)) {
      throw new ApiException(HttpStatus.CONFLICT, "Pick-up is only allowed from borrowDate to borrowDate + 2 days");
    }
    loan.setStatus(LoanStatus.BORROWED);
    return loanRepository.save(loan);
  }

  public Map<String, Object> getLoanDetail(Long loanId) {
    Loan loan = findLoan(loanId);
    List<RenewalLog> history = renewalLogRepository.findByLoanIdOrderByIdAsc(loanId);
    return Map.of("loan", loan, "history", history);
  }

  @Transactional
  public Map<String, Object> renewLoan(Long loanId, Integer extraDays) {
    if (extraDays == null || extraDays < 1 || extraDays > MAX_EXTRA_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "extraDays must be a whole number from 1 to 7");
    }
    Loan loan = findLoan(loanId);
    if (loan.getStatus() != LoanStatus.BORROWED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be renewed");
    }
    LocalDate today = getToday();
    long overdueDays = Math.max(ChronoUnit.DAYS.between(loan.getDueDate(), today), 0);
    if (overdueDays > MAX_OVERDUE_DAYS_TO_RENEW) {
      throw new ApiException(HttpStatus.CONFLICT, "Loan is more than 5 days overdue; return the book instead");
    }
    if (loan.getRenewalCount() >= MAX_RENEWAL_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum renewal limit (2) reached");
    }
    int usedDays = loanRepository.findByMemberIdAndStatus(loan.getMember().getId(), LoanStatus.BORROWED).stream()
        .mapToInt(Loan::getRenewedDays)
        .sum();
    if (usedDays + extraDays > MEMBER_RENEWAL_DAY_LIMIT) {
      throw new ApiException(HttpStatus.CONFLICT, "Member renewal quota (10 days on BORROWED loans) exceeded");
    }

    int fine = calculateLateFine(loan.getBook().getDailyFine(), loan.getBook().getPrice(), overdueDays);
    LocalDate oldDueDate = loan.getDueDate();
    LocalDate newDueDate = (overdueDays > 0 ? today : oldDueDate).plusDays(extraDays);
    loan.setDueDate(newDueDate);
    loan.setRenewalCount(loan.getRenewalCount() + 1);
    loan.setRenewedDays(loan.getRenewedDays() + extraDays);
    loan.setRenewalFine(loan.getRenewalFine() + fine);
    Loan saved = loanRepository.save(loan);

    RenewalLog log = new RenewalLog();
    log.setLoanId(loanId);
    log.setOldDueDate(oldDueDate);
    log.setNewDueDate(newDueDate);
    log.setExtraDays(extraDays);
    log.setFine(fine);
    log.setCreatedAt(today);
    renewalLogRepository.save(log);

    List<RenewalLog> history = renewalLogRepository.findByLoanIdOrderByIdAsc(loanId);
    return Map.of("loan", saved, "fine", fine, "history", history);
  }

  @Transactional
  public Loan returnLoan(Long loanId, String condition) {
    String normalizedCondition = condition == null ? "GOOD" : condition;
    if (!normalizedCondition.equals("GOOD") && !normalizedCondition.equals("MINOR_DAMAGE")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "condition must be GOOD or MINOR_DAMAGE");
    }
    Loan loan = findLoan(loanId);
    if (loan.getStatus() != LoanStatus.BORROWED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be returned");
    }
    LocalDate today = getToday();
    long lateDays = Math.max(ChronoUnit.DAYS.between(loan.getDueDate(), today), 0);
    int lateFine = calculateLateFine(loan.getBook().getDailyFine(), loan.getBook().getPrice(), lateDays);
    int damageFee = 0;
    if (normalizedCondition.equals("MINOR_DAMAGE")) {
      damageFee = (int) ((long) loan.getBook().getPrice() * 20 / 100);
    }
    int desiredPointChange = lateDays == 0 ? 10 : (lateDays <= 3 ? 0 : -10);
    Member member = loan.getMember();
    int oldPoints = member.getPoints();
    int newPoints = Math.max(0, oldPoints + desiredPointChange);
    int pointsChange = newPoints - oldPoints;
    member.setPoints(newPoints);
    memberRepository.save(member);

    loan.setStatus(LoanStatus.RETURNED);
    loan.setLateFine(lateFine);
    loan.setDamageFee(damageFee);
    loan.setPointsChange(pointsChange);
    loan.setReturnCondition(normalizedCondition);
    loan.setReturnedDate(today);
    return loanRepository.save(loan);
  }

  public Map<String, Object> memberReport(String fromRaw, String toRaw) {
    LocalDate from = parseStrictDate(fromRaw, "from");
    LocalDate to = parseStrictDate(toRaw, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }
    List<Loan> loans = loanRepository.findByStatusAndReturnedDateBetweenOrderByMemberIdAsc(LoanStatus.RETURNED, from, to);
    Map<Long, MemberReportRow> grouped = new LinkedHashMap<>();
    for (Loan loan : loans) {
      Long memberId = loan.getMember().getId();
      MemberReportRow row = grouped.computeIfAbsent(memberId, id -> new MemberReportRow(id, loan.getMember().getFullName()));
      row.addLoan((long) loan.getRenewalFine() + loan.getLateFine(), loan.getReturnedDate().isAfter(loan.getDueDate()));
    }
    List<MemberReportRow> report = new ArrayList<>(grouped.values());
    report.sort(Comparator.comparing(MemberReportRow::getMemberId));
    return Map.of("from", from.toString(), "to", to.toString(), "report", report);
  }

  public Loan createLoan(CreateLoanRequest request) {
    if (request == null || request.getMemberId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "memberId is required");
    }
    if (request.getBookId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "bookId is required");
    }
    LocalDate borrowDate = parseStrictDate(request.getBorrowDate(), "borrowDate");
    if (borrowDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "borrowDate cannot be in the past");
    }
    Member member = memberRepository.findById(request.getMemberId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Member not found"));
    Book book = bookRepository.findById(request.getBookId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Book not found"));
    if (loanRepository.countByMemberIdAndStatusIn(member.getId(), ACTIVE_STATUSES) >= MAX_ACTIVE_LOANS) {
      throw new ApiException(HttpStatus.CONFLICT, "A member holds at most 3 loans (RESERVED or BORROWED)");
    }

    Loan loan = new Loan();
    loan.setBook(book);
    loan.setMember(member);
    loan.setBorrowDate(borrowDate);
    loan.setDueDate(borrowDate.plusDays(LOAN_DAYS));
    loan.setStatus(LoanStatus.RESERVED);
    return loanRepository.save(loan);
  }
}
