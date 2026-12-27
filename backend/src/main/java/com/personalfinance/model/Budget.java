package com.personalfinance.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "budgets")
public class Budget {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long userId;
    private LocalDate monthStart;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;
    private String currency;
    @Column(precision = 19, scale = 4)
    private BigDecimal amount;
    @Version
    private long version;

    protected Budget() {}

    public Budget(long userId, String currency, LocalDate monthStart, Category category, BigDecimal amount) {
        this.userId = userId;
        this.currency = currency;
        revise(monthStart, category, amount);
    }

    public void revise(LocalDate monthStart, Category category, BigDecimal amount) {
        this.monthStart = monthStart;
        this.category = category;
        this.amount = amount;
    }

    public Long getId() { return id; }
    public LocalDate getMonthStart() { return monthStart; }
    public Category getCategory() { return category; }
    public String getCurrency() { return currency; }
    public BigDecimal getAmount() { return amount; }
    public long getVersion() { return version; }
}
