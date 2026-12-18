package com.booknest.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "renewal_logs")
public class RenewalLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "loan_id", nullable = false)
  private Long loanId;

  @Column(name = "old_due_date", nullable = false)
  private LocalDate oldDueDate;

  @Column(name = "new_due_date", nullable = false)
  private LocalDate newDueDate;

  @Column(name = "extra_days", nullable = false)
  private int extraDays;

  @Column(nullable = false)
  private int fine;

  @Column(name = "created_at", nullable = false)
  private LocalDate createdAt;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Long getLoanId() { return loanId; }
  public void setLoanId(Long loanId) { this.loanId = loanId; }

  public LocalDate getOldDueDate() { return oldDueDate; }
  public void setOldDueDate(LocalDate oldDueDate) { this.oldDueDate = oldDueDate; }

  public LocalDate getNewDueDate() { return newDueDate; }
  public void setNewDueDate(LocalDate newDueDate) { this.newDueDate = newDueDate; }

  public int getExtraDays() { return extraDays; }
  public void setExtraDays(int extraDays) { this.extraDays = extraDays; }

  public int getFine() { return fine; }
  public void setFine(int fine) { this.fine = fine; }

  public LocalDate getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDate createdAt) { this.createdAt = createdAt; }
}
