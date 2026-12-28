package com.personalfinance.model;

import com.personalfinance.enums.TransactionKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;

@Entity
@Immutable
@Table(name = "account_effects")
public class AccountEffect {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id")
    private TransactionEvent transaction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal signedAmount;

    @Column(nullable = false, length = 3)
    private String currency;

    protected AccountEffect() {
    }

    public AccountEffect(TransactionEvent transaction, Account account, BigDecimal signedAmount) {
        this.userId = transaction.getUserId();
        this.transaction = transaction;
        this.account = account;
        this.signedAmount = signedAmount;
        this.currency = account.getCurrency();
    }

    @PrePersist
    private void validateEffect() {
        MonetaryAmount.validate(signedAmount, currency);
        if (transaction.getDestinationAmount() != null && signedAmount.signum() > 0) {
            if (!currency.equals(transaction.getDestinationCurrency())
                    || signedAmount.compareTo(transaction.getDestinationAmount()) != 0) {
                throw new IllegalArgumentException("Incorrect converted credit");
            }
            return;
        }
        // Keep the destination addressable for editing without projecting an invented FX credit.
        if (transaction.getKind() == TransactionKind.TRANSFER && transaction.getStatus().outstanding()
                && transaction.getRuleId() != null && !currency.equals(transaction.getCurrency())
                && signedAmount.signum() == 0) return;
        BigDecimal expected = switch (transaction.getKind()) {
            case OPENING_BALANCE, TRANSFER, CREDIT_CARD_REPAYMENT -> signedAmount.abs();
            case INCOME, REFUND, SELL, BORROW, COLLECT -> signedAmount;
            case EXPENSE, BUY, LEND, REPAY -> signedAmount.negate();
        };
        if (!currency.equals(transaction.getCurrency()) || expected.compareTo(transaction.getAmount()) != 0) {
            throw new IllegalArgumentException("Effect does not match transaction amount or currency");
        }
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public TransactionEvent getTransaction() { return transaction; }
    public Account getAccount() { return account; }
    public BigDecimal getSignedAmount() { return signedAmount; }
    public String getCurrency() { return currency; }
}
