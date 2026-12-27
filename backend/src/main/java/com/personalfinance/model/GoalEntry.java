package com.personalfinance.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "goal_entries")
public class GoalEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long userId;
    private long goalId;
    private String kind;
    @Column(precision = 19, scale = 4)
    private BigDecimal amount;
    private LocalDate entryDate;
    private UUID operationId;

    protected GoalEntry() {}

    public GoalEntry(long userId, long goalId, String kind, BigDecimal amount, LocalDate entryDate, UUID operationId) {
        this.userId = userId;
        this.goalId = goalId;
        this.kind = kind;
        this.amount = amount;
        this.entryDate = entryDate;
        this.operationId = operationId;
    }

    public long getId() { return id; }
    public long getGoalId() { return goalId; }
    public String getKind() { return kind; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getEntryDate() { return entryDate; }
}
