package com.booknest.controller;

import com.booknest.service.LoanService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {
  private final LoanService loanService;

  public HealthController(LoanService loanService) {
    this.loanService = loanService;
  }

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of("ok", true, "today", loanService.getToday().toString());
  }
}
