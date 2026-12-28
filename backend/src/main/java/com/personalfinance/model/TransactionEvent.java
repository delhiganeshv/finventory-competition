package com.personalfinance.model;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transaction_events")
public class TransactionEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionStatus status;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(precision = 19, scale = 4)
    private BigDecimal destinationAmount;
    private String destinationCurrency;
    @Column(precision = 30, scale = 15)
    private BigDecimal appliedRate;
    private String reportingCurrency;
    @Column(precision = 30, scale = 15)
    private BigDecimal reportingRate;
    private Long debtId;
    @Column(precision = 19, scale = 4)
    private BigDecimal principal;
    @Column(precision = 19, scale = 4)
    private BigDecimal interest;
    @Column(precision = 19, scale = 4)
    private BigDecimal cashInterest;
    private Long investmentId;
    private String assetCurrency;
    @Column(precision = 30, scale = 12)
    private BigDecimal quantity;
    @Column(precision = 27, scale = 12)
    private BigDecimal unitPrice;
    @Column(precision = 19, scale = 4)
    private BigDecimal fees;
    @Column(precision = 19, scale = 4)
    private BigDecimal tradeAmount;

    public void conversion(String target, BigDecimal received, BigDecimal rate) {
        destinationCurrency = target;
        destinationAmount = received;
        appliedRate = rate;
    }

    public void reportIn(String target, BigDecimal rate) {
        reportingCurrency = target;
        reportingRate = rate;
    }

    public void debt(long id, BigDecimal principal, BigDecimal interest, BigDecimal cashInterest, BigDecimal rate) {
        debtId = id;
        this.principal = principal;
        this.interest = interest;
        this.cashInterest = cashInterest;
        appliedRate = rate;
    }

    public Long getDebtId() { return debtId; }
    public BigDecimal getPrincipal() { return principal; }
    public BigDecimal getInterest() { return interest; }
    public BigDecimal getCashInterest() { return cashInterest; }

    public void trade(long asset, String code, BigDecimal units, BigDecimal price, BigDecimal charges,
                      BigDecimal settlement, BigDecimal rate) {
        investmentId = asset;
        assetCurrency = code;
        quantity = units;
        unitPrice = price;
        fees = charges;
        tradeAmount = settlement;
        appliedRate = rate;
    }

    public BigDecimal getDestinationAmount() { return destinationAmount; }
    public String getDestinationCurrency() { return destinationCurrency; }
    public BigDecimal getAppliedRate() { return appliedRate; }
    public String getReportingCurrency() { return reportingCurrency; }
    public BigDecimal getReportingRate() { return reportingRate; }
    public Long getInvestmentId() { return investmentId; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getFees() { return fees; }
    public BigDecimal getTradeAmount() { return tradeAmount; }

    private LocalDate transactionDate;
    private LocalDate expectedDate;

    @Column(updatable = false)
    private Long ruleId;
    @Column(updatable = false)
    private LocalDate scheduledDate;
    private String postingIssue;

    public void schedule(long rule, LocalDate scheduled, String issue) {
        ruleId = rule;
        scheduledDate = scheduled;
        postingIssue = issue;
    }

    public Long getRuleId() { return ruleId; }
    public LocalDate getScheduledDate() { return scheduledDate; }
    public String getPostingIssue() { return postingIssue; }

    private String title;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    private String notes;

    @Column(updatable = false)
    private Long originalExpenseId;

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

    protected TransactionEvent() {
    }

    public TransactionEvent(Long userId, TransactionKind kind, TransactionStatus status, BigDecimal amount,
                            String currency, LocalDate transactionDate, Category category,
                            UUID operationId, String requestFingerprint) {
        this.userId = userId;
        this.kind = kind;
        this.status = status;
        this.amount = amount;
        this.currency = currency;
        this.transactionDate = transactionDate;
        this.category = category;
        this.operationId = operationId;
        this.requestFingerprint = requestFingerprint;
    }

    @PrePersist
    private void validateAmount() {
        MonetaryAmount.validate(amount, currency);
    }

    public TransactionEvent(Long userId, TransactionKind kind, TransactionStatus status, BigDecimal amount,
                            String currency, LocalDate transactionDate, Category category,
                            UUID operationId, String requestFingerprint, String title, String notes) {
        this(userId, kind, status, amount, currency, transactionDate, category, operationId, requestFingerprint);
        this.title = title;
        this.notes = notes;
    }

    public TransactionEvent refund(BigDecimal value, LocalDate date, UUID key, String fingerprint, String notes) {
        if (kind != TransactionKind.EXPENSE || status != TransactionStatus.POSTED) {
            throw new IllegalStateException("Expected a posted expense");
        }
        var refund = new TransactionEvent(userId, TransactionKind.REFUND, TransactionStatus.POSTED,
                value, currency, date, category, key, fingerprint, title, notes);
        refund.originalExpenseId = id;
        return refund;
    }

    public Long getOriginalExpenseId() { return originalExpenseId; }

    public void refundsChanged() {
        // Invalidate stale expense actions when the refundable amount changes.
        updatedAt = Instant.now();
    }

    public boolean editable() {
        return debtId == null && investmentId == null && kind != TransactionKind.OPENING_BALANCE && kind != TransactionKind.REFUND
                && (status.outstanding() || status == TransactionStatus.POSTED);
    }

    public void revise(BigDecimal amount, String currency, Category category,
                       LocalDate date, LocalDate expectedDate, String title, String notes) {
        if (!editable()) throw new IllegalStateException("Ineligible transaction edit");
        if (status == TransactionStatus.POSTED) transactionDate = date;
        else this.expectedDate = expectedDate;
        this.amount = amount;
        this.currency = currency;
        this.category = category;
        this.title = title;
        this.notes = notes;
        postingIssue = null;
        // Advance the version even when only the accounts changed.
        this.updatedAt = Instant.now();
    }

    public void transition(TransactionStatus next, LocalDate actualDate) {
        if (kind == TransactionKind.OPENING_BALANCE || !status.allows(next)) throw new IllegalStateException("Invalid transition");
        status = next;
        postingIssue = null;
        if (next != TransactionStatus.VOIDED) transactionDate = actualDate;
    }

    public LocalDate getExpectedDate() { return expectedDate; }
    public String getTitle() { return title; }
    public String getNotes() { return notes; }

    public void correctOpening(BigDecimal magnitude, LocalDate date) {
        if (kind != TransactionKind.OPENING_BALANCE || status != TransactionStatus.POSTED) {
            throw new IllegalStateException("Expected a posted opening");
        }
        MonetaryAmount.validate(magnitude, currency);
        amount = magnitude;
        transactionDate = date;
    }

    public TransactionKind getKind() { return kind; }
    public TransactionStatus getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public LocalDate getTransactionDate() { return transactionDate; }
    public Category getCategory() { return category; }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public UUID getOperationId() { return operationId; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
