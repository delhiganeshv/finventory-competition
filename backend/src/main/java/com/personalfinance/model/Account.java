package com.personalfinance.model;

import com.personalfinance.enums.AccountType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accounts")
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;

    @Column(nullable = false, length = 3)
    private String currency;

    private String icon;
    private String color;

    @Column(precision = 19, scale = 4)
    private BigDecimal creditLimit;

    @Column(nullable = false)
    private boolean archived;

    @Column(nullable = false, updatable = false)
    private UUID operationId;

    @Column(nullable = false, updatable = false)
    private String requestFingerprint;

    @Version
    private long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    protected Account() {
    }

    public Account(Long userId, String name, AccountType type, String currency, BigDecimal creditLimit,
                   UUID operationId, String requestFingerprint) {
        this.userId = userId;
        this.name = name;
        this.type = type;
        this.currency = currency;
        this.creditLimit = creditLimit;
        this.operationId = operationId;
        this.requestFingerprint = requestFingerprint;
    }

    @PrePersist
    private void validateLimit() {
        MonetaryAmount.validate(creditLimit, currency);
    }

    public void edit(String name, String icon, String color, BigDecimal creditLimit) {
        MonetaryAmount.validate(creditLimit, currency);
        this.name = name;
        this.icon = icon;
        this.color = color;
        this.creditLimit = creditLimit;
    }

    public void archive() { archived = true; }
    public void restore() { archived = false; }

    public void openingCorrected() {
        // Dirty the aggregate root so a correction also advances its optimistic version.
        updatedAt = Instant.now();
    }

    public String getIcon() { return icon; }
    public String getColor() { return color; }
    public String getName() { return name; }
    public AccountType getType() { return type; }
    public String getCurrency() { return currency; }
    public BigDecimal getCreditLimit() { return creditLimit; }
    public boolean isArchived() { return archived; }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public UUID getOperationId() { return operationId; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
