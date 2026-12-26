package com.personalfinance.enums;

public enum TransactionStatus {
    UPCOMING, PENDING, POSTED, CANCELLED, VOIDED;

    public boolean outstanding() {
        return this == UPCOMING || this == PENDING;
    }

    public boolean allows(TransactionStatus next) {
        return switch (this) {
            case UPCOMING -> next == PENDING || next == POSTED || next == CANCELLED;
            case PENDING -> next == POSTED || next == CANCELLED;
            case POSTED -> next == VOIDED;
            case CANCELLED, VOIDED -> false;
        };
    }
}
