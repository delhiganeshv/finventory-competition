package com.personalfinance.pojo.response;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.model.AccountEffect;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

public record TransactionResponse(long id, TransactionKind type, TransactionStatus status, String title,
                                  String amount, String currency, String signedAmount, long accountId,
                                  String accountName, Long destinationAccountId, String destinationAccountName,
                                  String destinationSignedAmount, String destinationCurrency, String rate,
                                  Long categoryId, String categoryName, LocalDate date,
                                  LocalDate expectedDate, boolean overdue, long version, String notes, Instant createdAt, Instant updatedAt,
                                  Long originalExpenseId, String refundedAmount, String refundableAmount, boolean canRefund, List<TagResponse> tags,
                                  Long ruleId, LocalDate scheduledDate, String postingIssue) {
    public static TransactionResponse from(AccountEffect effect, AccountEffect destination, LocalDate today,
                                           BigDecimal refunded, List<TagResponse> tags) {
        var event = effect.getTransaction();
        var account = effect.getAccount();
        var category = event.getCategory();
        boolean expense = event.getKind() == TransactionKind.EXPENSE && event.getStatus() == TransactionStatus.POSTED;
        if (refunded == null) refunded = BigDecimal.ZERO;
        return new TransactionResponse(event.getId(), event.getKind(), event.getStatus(), event.getTitle(),
                decimal(event.getAmount()), event.getCurrency(), decimal(effect.getSignedAmount()),
                account.getId(), account.getName(),
                destination == null ? null : destination.getAccount().getId(),
                destination == null ? null : destination.getAccount().getName(),
                destination == null || destination.getSignedAmount().signum() == 0 ? null : decimal(destination.getSignedAmount()),
                destination == null ? null : destination.getCurrency(), decimal(event.getAppliedRate()),
                category == null ? null : category.getId(),
                category == null ? null : category.getName(), event.getTransactionDate(),
                event.getExpectedDate(), event.getStatus() == TransactionStatus.UPCOMING && event.getExpectedDate() != null
                        && event.getExpectedDate().isBefore(today),
                event.getVersion(), event.getNotes(),
                event.getCreatedAt(), event.getUpdatedAt(), event.getOriginalExpenseId(),
                expense ? decimal(refunded) : null, expense ? decimal(event.getAmount().subtract(refunded)) : null,
                expense && event.getAmount().compareTo(refunded) > 0 && !account.isArchived() && !category.isArchived(), tags,
                event.getRuleId(), event.getScheduledDate(), event.getPostingIssue());
    }

    @Schema(name = "TransactionHistory")
    public record History(List<TransactionResponse> items, int page, int size, long totalElements) {}
}
