package com.booknest.dto;

public class CreateLoanRequest {
  private Long memberId;
  private Long bookId;
  private String borrowDate;

  public Long getMemberId() { return memberId; }
  public void setMemberId(Long memberId) { this.memberId = memberId; }

  public Long getBookId() { return bookId; }
  public void setBookId(Long bookId) { this.bookId = bookId; }

  public String getBorrowDate() { return borrowDate; }
  public void setBorrowDate(String borrowDate) { this.borrowDate = borrowDate; }
}
