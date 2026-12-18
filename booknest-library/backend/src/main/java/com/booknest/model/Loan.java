package com.booknest.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "loans")
public class Loan {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "book_id", nullable = false)
  private Book book;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "member_id", nullable = false)
  private Member member;

  @Column(name = "borrow_date", nullable = false)
  private LocalDate borrowDate;

  @Column(name = "due_date", nullable = false)
  private LocalDate dueDate;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private LoanStatus status = LoanStatus.RESERVED;

  @Column(name = "renewal_count", nullable = false)
  private int renewalCount = 0;

  @Column(name = "renewed_days", nullable = false)
  private int renewedDays = 0;

  @Column(name = "renewal_fine", nullable = false)
  private int renewalFine = 0;

  @Column(name = "late_fine", nullable = false)
  private int lateFine = 0;

  @Column(name = "damage_fee", nullable = false)
  private int damageFee = 0;

  @Column(name = "points_change", nullable = false)
  private int pointsChange = 0;

  @Column(name = "return_condition", length = 20)
  private String returnCondition;

  @Column(name = "returned_date")
  private LocalDate returnedDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Book getBook() { return book; }
  public void setBook(Book book) { this.book = book; }

  public Member getMember() { return member; }
  public void setMember(Member member) { this.member = member; }

  public LocalDate getBorrowDate() { return borrowDate; }
  public void setBorrowDate(LocalDate borrowDate) { this.borrowDate = borrowDate; }

  public LocalDate getDueDate() { return dueDate; }
  public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

  public LoanStatus getStatus() { return status; }
  public void setStatus(LoanStatus status) { this.status = status; }

  public int getRenewalCount() { return renewalCount; }
  public void setRenewalCount(int renewalCount) { this.renewalCount = renewalCount; }

  public int getRenewedDays() { return renewedDays; }
  public void setRenewedDays(int renewedDays) { this.renewedDays = renewedDays; }

  public int getRenewalFine() { return renewalFine; }
  public void setRenewalFine(int renewalFine) { this.renewalFine = renewalFine; }

  public int getLateFine() { return lateFine; }
  public void setLateFine(int lateFine) { this.lateFine = lateFine; }

  public int getDamageFee() { return damageFee; }
  public void setDamageFee(int damageFee) { this.damageFee = damageFee; }

  public int getPointsChange() { return pointsChange; }
  public void setPointsChange(int pointsChange) { this.pointsChange = pointsChange; }

  public String getReturnCondition() { return returnCondition; }
  public void setReturnCondition(String returnCondition) { this.returnCondition = returnCondition; }

  public LocalDate getReturnedDate() { return returnedDate; }
  public void setReturnedDate(LocalDate returnedDate) { this.returnedDate = returnedDate; }
}
