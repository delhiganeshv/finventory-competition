package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.MonetaryAmount;
import com.personalfinance.model.TransactionEvent;
import com.personalfinance.pojo.request.MarketRequest.Quote;
import com.personalfinance.pojo.response.Portfolio;
import com.personalfinance.repository.AccountEffectRepository.Position;
import com.personalfinance.repository.DebtRepository;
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

    public CurrencyService(MarketRepository market, UserPreferencesRepository preferences, AuthenticatedUser owner) {
        this.market = market;
        this.preferences = preferences;
        this.owner = owner;
    }

    public record Summary(String currency, String cash, String income, String expenses, List<String> missing,
                          String assets, String liabilities, String netWorth, String borrowed, String lent,
                          String portfolio, String realized, String unrealized, String interestPaid, String interestReceived) {}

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
        return lookup(owner.id(), source, target, date);
    }

    BigDecimal lookup(long userId, String source, String target, LocalDate date) {
        if (source.equals(target)) return ONE;
        return market.latest(userId, source, target, date).orElse(null);
    }

    BigDecimal execution(String source, String target, LocalDate date, String supplied) {
        return execution(owner.id(), source, target, date, supplied);
    }

    BigDecimal execution(long userId, String source, String target, LocalDate date, String supplied) {
        if (source.equals(target) && supplied != null) throw new InvalidFieldException("rate");
        var rate = supplied == null ? lookup(userId, source, target, date) : positive(supplied, "rate");
        if (rate == null) throw new BusinessConflictException();
        return rate;
    }

    void snapshot(TransactionEvent event) {
        var target = preferences.findById(event.getUserId()).orElseThrow(ResourceNotFoundException::new).getReportingCurrency();
        event.reportIn(target, lookup(event.getUserId(), event.getCurrency(), target, event.getTransactionDate()));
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
    Summary summary(LocalDate start, LocalDate end, String target, LocalDate today, Portfolio portfolio,
                    List<Position> accounts, List<DebtRepository.Position> loans) {
        var rates = observations(target);
        var missing = new TreeSet<String>();
        var assets = ZERO;
        var liabilities = ZERO;
        boolean assetsKnown = true;
        boolean liabilitiesKnown = true;
        // Preserve grouped account cash while classifying each signed position before netting.
        var balances = new TreeMap<String, BigDecimal>();
        for (var account : accounts) {
            balances.merge(account.getAccount().getCurrency(), account.getBalance(), BigDecimal::add);
            var signed = account.getBalance();
            if (signed.signum() == 0) continue;
            var rate = rates.at(account.getAccount().getCurrency(), today);
            if (rate == null) {
                missing.add(account.getAccount().getCurrency() + " → " + target + " · " + today);
                if (signed.signum() > 0) assetsKnown = false;
                else liabilitiesKnown = false;
            } else if (signed.signum() > 0) assets = assets.add(round(signed.multiply(rate), target));
            else liabilities = liabilities.subtract(round(signed.multiply(rate), target));
        }
        var cash = ZERO;
        for (var position : balances.entrySet()) {
            if (position.getValue().signum() == 0) continue;
            var rate = rates.at(position.getKey(), today);
            if (rate == null) missing.add(position.getKey() + " → " + target + " · " + today);
            else cash = cash.add(round(position.getValue().multiply(rate), target));
        }
        var balance = assetsKnown && liabilitiesKnown ? decimal(cash) : null;
        var borrowed = ZERO;
        var lent = ZERO;
        boolean borrowedKnown = true;
        boolean lentKnown = true;
        for (var debt : loans) {
            if (debt.getOutstanding().signum() == 0) continue;
            var rate = rates.at(debt.getCurrency(), today);
            if (rate == null) {
                missing.add(debt.getCurrency() + " → " + target + " · " + today);
                if (debt.getBorrowed()) borrowedKnown = false;
                else lentKnown = false;
            } else {
                var principal = round(debt.getOutstanding().multiply(rate), target);
                if (debt.getBorrowed()) borrowed = borrowed.add(principal);
                else lent = lent.add(principal);
            }
        }
        assetsKnown &= lentKnown && portfolio.value() != null;
        liabilitiesKnown &= borrowedKnown;
        liabilities = liabilities.add(borrowed);
        assets = assets.add(lent);
        if (portfolio.value() != null) assets = assets.add(new BigDecimal(portfolio.value()));
        if (portfolio.realized() == null) missing.add("Historical rates for investment sales");
        for (var holding : portfolio.holdings()) {
            if (holding.converted() == null && new BigDecimal(holding.quantity()).signum() > 0) {
                if (holding.price() == null) missing.add("Price: " + holding.name());
                if (holding.rate() == null) missing.add(holding.currency() + " → " + target + " · " + today);
            }
        }
        var paid = ZERO;
        var received = ZERO;
        boolean interestComplete = true;
        var income = ZERO;
        var expenses = ZERO;
        boolean complete = true;
        for (var event : market.ordinary(owner.id(), start, end)) {
            var rate = target.equals(event.getReportingCurrency()) ? event.getReportingRate() : null;
            if (rate == null) rate = rates.at(event.getCurrency(), event.getTransactionDate());
            if (rate == null) {
                missing.add(event.getCurrency() + " → " + target + " · " + event.getTransactionDate());
                if (event.getDebtId() != null) interestComplete = false;
                complete = false;
                continue;
            }
            var flow = event.getDebtId() == null ? event.getAmount() : event.getCashInterest();
            var amount = round(flow.multiply(rate), target);
            switch (event.getKind()) {
                case REPAY -> {
                    paid = paid.add(amount);
                    expenses = expenses.add(amount);
                }
                case COLLECT -> {
                    received = received.add(amount);
                    income = income.add(amount);
                }
                case INCOME -> income = income.add(amount);
                case EXPENSE -> expenses = expenses.add(amount);
                case REFUND -> expenses = expenses.subtract(amount);
                default -> throw new IllegalStateException("Unexpected reporting flow");
            }
        }
        return new Summary(target, balance, complete ? decimal(income) : null,
                complete ? decimal(expenses) : null, List.copyOf(missing),
                assetsKnown ? decimal(assets) : null, liabilitiesKnown ? decimal(liabilities) : null,
                assetsKnown && liabilitiesKnown ? decimal(assets.subtract(liabilities)) : null,
                borrowedKnown ? decimal(borrowed) : null, lentKnown ? decimal(lent) : null,
                portfolio.value(), portfolio.realized(), portfolio.unrealized(),
                interestComplete ? decimal(paid) : null, interestComplete ? decimal(received) : null);
    }
}
