package com.booknest.dto;

public class MemberReportRow {
  private final Long memberId;
  private final String fullName;
  private int returnedCount;
  private int lateReturnCount;
  private long totalFine;

  public MemberReportRow(Long memberId, String fullName) {
    this.memberId = memberId;
    this.fullName = fullName;
  }

  public void addLoan(long fine, boolean late) {
    this.returnedCount += 1;
    this.totalFine += fine;
    if (late) {
      this.lateReturnCount += 1;
    }
  }

  public Long getMemberId() { return memberId; }
  public String getFullName() { return fullName; }
  public int getReturnedCount() { return returnedCount; }
  public int getLateReturnCount() { return lateReturnCount; }
  public long getTotalFine() { return totalFine; }
}
