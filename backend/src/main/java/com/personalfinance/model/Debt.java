package com.personalfinance.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "debts")
public class Debt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long userId;
    private boolean borrowed;
    private String title;
    private String counterparty;
    private String currency;
    @Column(precision = 19, scale = 4)
    private BigDecimal principal;
    private LocalDate startDate;
    private LocalDate dueDate;
    @Version
    private long version;

    protected Debt() {}

    public Debt(long userId, boolean borrowed, String title, String counterparty, String currency,
                BigDecimal principal, LocalDate startDate, LocalDate dueDate) {
        this.userId = userId;
        this.borrowed = borrowed;
        this.currency = currency;
        this.principal = principal;
        this.startDate = startDate;
        revise(title, counterparty, dueDate);
    }

    public void revise(String title, String counterparty, LocalDate dueDate) {
        this.title = title.strip();
        this.counterparty = counterparty == null ? null : counterparty.strip();
        this.dueDate = dueDate;
    }

    public Long getId() { return id; }
    public boolean isBorrowed() { return borrowed; }
    public String getTitle() { return title; }
    public String getCounterparty() { return counterparty; }
    public String getCurrency() { return currency; }
    public BigDecimal getPrincipal() { return principal; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getDueDate() { return dueDate; }
    public long getVersion() { return version; }
}
