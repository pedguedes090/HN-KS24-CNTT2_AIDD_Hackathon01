package com.booknest.repository;

import com.booknest.model.Book;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookRepository extends JpaRepository<Book, Long> {
  List<Book> findAllByOrderByIdAsc();
}
