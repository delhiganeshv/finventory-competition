package com.personalfinance.pojo.response;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.model.AccountEffect;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

public record TransactionResponse(long id, TransactionKind type, TransactionStatus status, String title,
                                  String amount, String currency, String signedAmount, long accountId,
                                  String accountName, Long destinationAccountId, String destinationAccountName,
                                  String destinationSignedAmount, Long categoryId, String categoryName, LocalDate date,
                                  LocalDate expectedDate, boolean overdue, long version, String notes, Instant createdAt, Instant updatedAt) {
    public static TransactionResponse from(AccountEffect effect, AccountEffect destination, LocalDate today) {
        var event = effect.getTransaction();
        var account = effect.getAccount();
        var category = event.getCategory();
        return new TransactionResponse(event.getId(), event.getKind(), event.getStatus(), event.getTitle(),
                decimal(event.getAmount()), event.getCurrency(), decimal(effect.getSignedAmount()),
                account.getId(), account.getName(),
                destination == null ? null : destination.getAccount().getId(),
                destination == null ? null : destination.getAccount().getName(),
                destination == null ? null : decimal(destination.getSignedAmount()),
                category == null ? null : category.getId(),
                category == null ? null : category.getName(), event.getTransactionDate(),
                event.getExpectedDate(), event.getStatus() == TransactionStatus.UPCOMING && event.getExpectedDate().isBefore(today),
                event.getVersion(), event.getNotes(),
                event.getCreatedAt(), event.getUpdatedAt());
    }

    @Schema(name = "TransactionHistory")
    public record History(List<TransactionResponse> items, int page, int size, long totalElements) {}
}
