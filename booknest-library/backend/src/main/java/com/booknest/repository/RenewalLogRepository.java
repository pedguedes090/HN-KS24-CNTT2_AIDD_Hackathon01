package com.booknest.repository;

import com.booknest.model.RenewalLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RenewalLogRepository extends JpaRepository<RenewalLog, Long> {
  List<RenewalLog> findByLoanIdOrderByIdAsc(Long loanId);
}
