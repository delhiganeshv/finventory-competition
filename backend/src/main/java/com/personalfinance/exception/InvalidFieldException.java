package com.personalfinance.exception;

public class InvalidFieldException extends RuntimeException {
    private final String field;

    public InvalidFieldException(String field) {
        this.field = field;
    }

    public String field() { return field; }
}
