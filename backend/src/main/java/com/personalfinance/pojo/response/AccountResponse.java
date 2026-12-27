package com.personalfinance.pojo.response;

import com.personalfinance.enums.AccountType;
import com.personalfinance.enums.TransactionKind;
import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.model.AccountEffect;
import com.personalfinance.repository.AccountEffectRepository.Position;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AccountResponse(long id, String name, AccountType type, String currency, String icon, String color,
                              String creditLimit, boolean archived, long version, String balance,
                              String projectedBalance, String openingBalance, LocalDate openingDate, boolean canCorrectOpening) {
    public static AccountResponse from(Position position) {
        var account = position.getAccount();
        return new AccountResponse(account.getId(), account.getName(), account.getType(), account.getCurrency(),
                account.getIcon(), account.getColor(), decimal(account.getCreditLimit()), account.isArchived(),
                account.getVersion(), decimal(position.getBalance()), decimal(position.getProjectedBalance()), decimal(position.getOpeningBalance()),
                position.getOpeningDate(), position.getOpeningDate() != null && position.getOrdinaryCount() == 0);
    }

    public static String decimal(BigDecimal amount) {
        return amount == null ? null : amount.stripTrailingZeros().toPlainString();
    }

    @Schema(name = "CurrencyPosition")
    public record Total(String currency, String balance) {}

    @Schema(name = "AccountOverview")
    public record Overview(List<AccountResponse> items, int page, int size, long totalElements, List<Total> totals) {}

    @Schema(name = "AccountHistoryEntry")
    public record Entry(long id, TransactionKind kind, TransactionStatus status, LocalDate date,
                        String amount, String signedAmount, String currency) {
        public static Entry from(AccountEffect effect) {
            var event = effect.getTransaction();
            return new Entry(event.getId(), event.getKind(), event.getStatus(), event.getTransactionDate(),
                    decimal(effect.getSignedAmount().abs()), decimal(effect.getSignedAmount()), effect.getCurrency());
        }
    }

    @Schema(name = "AccountHistory")
    public record History(List<Entry> items, int page, int size, long totalElements) {}
}
