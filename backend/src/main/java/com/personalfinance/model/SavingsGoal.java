package com.personalfinance.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "savings_goals")
public class SavingsGoal {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long userId;
    private String name;
    private String description;
    private String currency;
    @Column(precision = 19, scale = 4)
    private BigDecimal target;
    private LocalDate targetDate;
    private boolean archived;
    private UUID operationId;
    private String requestFingerprint;
    // All mutations lock this row. Entry appends also advance the version.
    private long version;

    protected SavingsGoal() {}

    public SavingsGoal(long userId, String currency, UUID operationId, String fingerprint, String name,
                       String description, BigDecimal target, LocalDate targetDate) {
        this.userId = userId;
        this.currency = currency;
        this.operationId = operationId;
        this.requestFingerprint = fingerprint;
        this.name = name;
        this.description = description;
        this.target = target;
        this.targetDate = targetDate;
    }

    public void revise(String name, String description, BigDecimal target, LocalDate targetDate) {
        this.name = name;
        this.description = description;
        this.target = target;
        this.targetDate = targetDate;
        version++;
    }

    public void archive() { archived = true; version++; }
    public void recordEntry() { version++; }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getCurrency() { return currency; }
    public BigDecimal getTarget() { return target; }
    public LocalDate getTargetDate() { return targetDate; }
    public boolean isArchived() { return archived; }
    public long getVersion() { return version; }
    public String getRequestFingerprint() { return requestFingerprint; }
}
