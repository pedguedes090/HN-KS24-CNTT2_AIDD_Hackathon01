package com.booknest.repository;

import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoanRepository extends JpaRepository<Loan, Long> {
  List<Loan> findAllByOrderByIdAsc();

  long countByMemberIdAndStatusIn(Long memberId, List<LoanStatus> statuses);

  List<Loan> findByMemberIdAndStatus(Long memberId, LoanStatus status);

  List<Loan> findByStatusAndReturnedDateBetweenOrderByMemberIdAsc(LoanStatus status, LocalDate from, LocalDate to);
}
