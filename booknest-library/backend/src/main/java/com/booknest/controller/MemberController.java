package com.booknest.controller;

import com.booknest.model.Member;
import com.booknest.service.LoanService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members")
public class MemberController {
  private final LoanService loanService;

  public MemberController(LoanService loanService) {
    this.loanService = loanService;
  }

  @GetMapping
  public Map<String, List<Member>> listMembers() {
    return Map.of("members", loanService.listMembers());
  }
}
