package com.booknest.controller;

import com.booknest.model.Book;
import com.booknest.service.LoanService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/books")
public class BookController {
  private final LoanService loanService;

  public BookController(LoanService loanService) {
    this.loanService = loanService;
  }

  @GetMapping
  public Map<String, List<Book>> listBooks() {
    return Map.of("books", loanService.listBooks());
  }
}
