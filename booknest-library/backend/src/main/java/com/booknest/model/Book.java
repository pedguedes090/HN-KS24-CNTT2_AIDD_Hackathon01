package com.booknest.model;

import jakarta.persistence.*;

@Entity
@Table(name = "books")
public class Book {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 150)
  private String title;

  @Column(nullable = false, length = 100)
  private String author;

  @Column(nullable = false)
  private int price;

  @Column(name = "daily_fine", nullable = false)
  private int dailyFine;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public String getTitle() { return title; }
  public void setTitle(String title) { this.title = title; }

  public String getAuthor() { return author; }
  public void setAuthor(String author) { this.author = author; }

  public int getPrice() { return price; }
  public void setPrice(int price) { this.price = price; }

  public int getDailyFine() { return dailyFine; }
  public void setDailyFine(int dailyFine) { this.dailyFine = dailyFine; }
}
