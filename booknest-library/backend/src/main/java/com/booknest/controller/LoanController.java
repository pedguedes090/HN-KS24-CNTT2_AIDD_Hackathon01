package com.booknest.controller;

import com.booknest.dto.CreateLoanRequest;
import com.booknest.exception.ApiException;
import com.booknest.model.Loan;
import com.booknest.service.LoanService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/loans")
public class LoanController {
  private final LoanService loanService;
  private final ObjectMapper objectMapper;

  public LoanController(LoanService loanService, ObjectMapper objectMapper) {
    this.loanService = loanService;
    this.objectMapper = objectMapper;
  }

  @GetMapping
  public Map<String, List<Loan>> listLoans(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String memberId) {
    return Map.of("loans", loanService.listLoans(status, keyword, memberId));
  }

  @GetMapping("/{id}")
  public Map<String, Object> getLoanDetail(@PathVariable Long id) {
    return loanService.getLoanDetail(id);
  }

  @PostMapping("/{id}/pickup")
  public Map<String, Loan> pickUpLoan(@PathVariable Long id) {
    return Map.of("loan", loanService.pickUpLoan(id));
  }

  @PostMapping("/{id}/renew")
  public Map<String, Object> renewLoan(@PathVariable Long id, HttpServletRequest request) {
    JsonNode body = readJsonBody(request);
    JsonNode value = body != null && body.isObject() ? body.get("extraDays") : null;
    Integer extraDays = value != null && value.isIntegralNumber() && value.canConvertToInt() ? value.intValue() : null;
    return loanService.renewLoan(id, extraDays);
  }

  @PostMapping("/{id}/return")
  public Map<String, Loan> returnLoan(@PathVariable Long id, HttpServletRequest request) {
    JsonNode body = readJsonBody(request);
    String condition = null;
    if (body != null && !body.isNull()) {
      if (!body.isObject()) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "condition must be GOOD or MINOR_DAMAGE");
      }
      JsonNode value = body.get("condition");
      if (value != null) {
        if (!value.isTextual()) {
          throw new ApiException(HttpStatus.BAD_REQUEST, "condition must be GOOD or MINOR_DAMAGE");
        }
        condition = value.asText();
      }
    }
    return Map.of("loan", loanService.returnLoan(id, condition));
  }

  @PostMapping
  public ResponseEntity<Map<String, Loan>> createLoan(@RequestBody CreateLoanRequest request) {
    Loan created = loanService.createLoan(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("loan", created));
  }

  /** Reads an optional JSON body without requiring a Content-Type header (empty body means no data). */
  private JsonNode readJsonBody(HttpServletRequest request) {
    try {
      byte[] bytes = request.getInputStream().readAllBytes();
      if (bytes.length == 0) {
        return null;
      }
      String text = new String(bytes, StandardCharsets.UTF_8).trim();
      if (text.isEmpty()) {
        return null;
      }
      return objectMapper.readTree(text);
    } catch (IOException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid JSON payload");
    }
  }
}
