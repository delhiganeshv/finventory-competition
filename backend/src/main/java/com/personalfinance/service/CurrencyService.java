package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.MonetaryAmount;
import com.personalfinance.model.TransactionEvent;
import com.personalfinance.pojo.request.MarketRequest.Quote;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.MarketRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;
import java.util.List;
import java.util.TreeSet;
import java.util.TreeMap;
import java.util.HashMap;
import java.util.NavigableMap;

import static com.personalfinance.pojo.response.AccountResponse.decimal;
import static java.math.BigDecimal.*;

@Service
public class CurrencyService {
    private final MarketRepository market;
    private final UserPreferencesRepository preferences;
    private final AuthenticatedUser owner;
    private final AccountEffectRepository effects;

    public CurrencyService(MarketRepository market, UserPreferencesRepository preferences, AuthenticatedUser owner,
                           AccountEffectRepository effects) {
        this.market = market;
        this.preferences = preferences;
        this.owner = owner;
        this.effects = effects;
    }

    public record Summary(String currency, String cash, String income, String expenses, List<String> missing) {}

    LocalDate today() {
        return LocalDate.now(ZoneId.of(preferences.findById(owner.id()).orElseThrow(ResourceNotFoundException::new).getTimezone()));
    }

    static int digits(String code) {
        try {
            MonetaryAmount.validate(null, code);
            return Math.min(4, Currency.getInstance(code).getDefaultFractionDigits());
        } catch (IllegalArgumentException invalid) {
            throw new InvalidFieldException("currency");
        }
    }

    static BigDecimal positive(String input, String field) {
        var amount = new BigDecimal(input);
        if (amount.signum() <= 0) throw new InvalidFieldException(field);
        return amount;
    }

    static BigDecimal round(BigDecimal amount, String currency) {
        return amount.setScale(digits(currency), RoundingMode.HALF_UP);
    }

    static BigDecimal settle(BigDecimal amount, String currency) {
        var result = round(amount, currency);
        if (result.signum() <= 0 || result.precision() - result.scale() > 15) throw new InvalidFieldException("amount");
        return result;
    }

    @Transactional
    public Quote save(Quote quote) {
        digits(quote.source());
        digits(quote.target());
        if (quote.source().equals(quote.target())) throw new InvalidFieldException("target");
        if (quote.date().getYear() < 1 || quote.date().isAfter(today())) throw new InvalidFieldException("date");
        market.saveRate(owner.id(), quote.source(), quote.target(), quote.date(), positive(quote.rate(), "rate"));
        return quote;
    }

    @Transactional(readOnly = true)
    public List<Quote> rates() {
        return market.rates(owner.id()).stream()
                .map(r -> new Quote(r.getSource(), r.getTarget(), r.getDate(), decimal(r.getRate()))).toList();
    }

    BigDecimal lookup(String source, String target, LocalDate date) {
        if (source.equals(target)) return ONE;
        return market.latest(owner.id(), source, target, date).orElse(null);
    }

    BigDecimal execution(String source, String target, LocalDate date, String supplied) {
        if (source.equals(target) && supplied != null) throw new InvalidFieldException("rate");
        var rate = supplied == null ? lookup(source, target, date) : positive(supplied, "rate");
        if (rate == null) throw new BusinessConflictException();
        return rate;
    }

    void snapshot(TransactionEvent event) {
        var target = preferences.findById(event.getUserId()).orElseThrow(ResourceNotFoundException::new).getReportingCurrency();
        event.reportIn(target, lookup(event.getCurrency(), target, event.getTransactionDate()));
    }

    /** One snapshot of all direct observations for a reporting currency. */
    static final class Rates {
        private final String target;
        private final HashMap<String, NavigableMap<LocalDate, BigDecimal>> history = new HashMap<>();

        Rates(String target, List<MarketRepository.Observation> rows) {
            this.target = target;
            for (var row : rows) {
                if (target.equals(row.getTarget())) {
                    history.computeIfAbsent(row.getSource(), ignored -> new TreeMap<>()).put(row.getDate(), row.getRate());
                }
            }
        }

        BigDecimal at(String source, LocalDate date) {
            if (source.equals(target)) return ONE;
            var dates = history.get(source);
            var observation = dates == null ? null : dates.floorEntry(date);
            return observation == null ? null : observation.getValue();
        }
    }

    Rates observations(String target) {
        return new Rates(target, market.rates(owner.id()));
    }

    // Keep original-currency charts and budgets independent of conversion coverage.
    Summary summary(LocalDate start, LocalDate end, String target, LocalDate today) {
        var rates = observations(target);
        var missing = new TreeSet<String>();
        var cash = ZERO;
        for (var position : effects.totals(owner.id())) {
            if (position.getBalance().signum() == 0) continue;
            var rate = rates.at(position.getCurrency(), today);
            if (rate == null) missing.add(position.getCurrency() + " → " + target + " · " + today);
            else cash = cash.add(round(position.getBalance().multiply(rate), target));
        }
        var balance = missing.isEmpty() ? decimal(cash) : null;
        var income = ZERO;
        var expenses = ZERO;
        boolean complete = true;
        for (var event : market.ordinary(owner.id(), start, end)) {
            var rate = target.equals(event.getReportingCurrency()) ? event.getReportingRate() : null;
            if (rate == null) rate = rates.at(event.getCurrency(), event.getTransactionDate());
            if (rate == null) {
                missing.add(event.getCurrency() + " → " + target + " · " + event.getTransactionDate());
                complete = false;
                continue;
            }
            var amount = round(event.getAmount().multiply(rate), target);
            switch (event.getKind()) {
                case INCOME -> income = income.add(amount);
                case EXPENSE -> expenses = expenses.add(amount);
                case REFUND -> expenses = expenses.subtract(amount);
                default -> throw new IllegalStateException("Unexpected reporting flow");
            }
        }
        return new Summary(target, balance, complete ? decimal(income) : null,
                complete ? decimal(expenses) : null, List.copyOf(missing));
    }
}
