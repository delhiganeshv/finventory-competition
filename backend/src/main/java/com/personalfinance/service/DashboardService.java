package com.personalfinance.service;

import com.personalfinance.enums.TransactionKind;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.pojo.response.DashboardResponse;
import com.personalfinance.pojo.response.DashboardResponse.*;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.DashboardRepository;
import com.personalfinance.repository.DebtRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static com.personalfinance.pojo.response.AccountResponse.decimal;
import static java.math.BigDecimal.ZERO;

@Service
public class DashboardService {
    public enum Period { CURRENT_MONTH, PREVIOUS_MONTH, CURRENT_YEAR, CUSTOM }

    private final DebtRepository debts;
    private final InvestmentService investments;
    private final CurrencyService fx;
    private final AuthenticatedUser owner;
    private final UserPreferencesRepository preferences;
    private final AccountEffectRepository effects;
    private final DashboardRepository events;

    public DashboardService(AuthenticatedUser owner, UserPreferencesRepository preferences,
                            AccountEffectRepository effects, DashboardRepository events, CurrencyService fx,
                            InvestmentService investments, DebtRepository debts) {
        this.debts = debts;
        this.investments = investments;
        this.fx = fx;
        this.owner = owner;
        this.preferences = preferences;
        this.effects = effects;
        this.events = events;
    }

    record Range(LocalDate from, LocalDate to) {
        static Range resolve(Period period, LocalDate today, LocalDate from, LocalDate to) {
            if (period == Period.CUSTOM) {
                if (from == null || to == null || from.isAfter(to) || from.getYear() < 1 || to.getYear() > 9999) {
                    throw new InvalidFieldException("from");
                }
                return new Range(from, to);
            }
            if (from != null || to != null) throw new InvalidFieldException("period");
            if (period == Period.CURRENT_YEAR) return new Range(today.withDayOfYear(1), today.withMonth(12).withDayOfMonth(31));
            var month = today.withDayOfMonth(1);
            if (period == Period.PREVIOUS_MONTH) month = month.minusMonths(1);
            return new Range(month, month.plusMonths(1).minusDays(1));
        }

        String grouping() {
            long days = ChronoUnit.DAYS.between(from, to);
            if (days < 62) return "day";
            return days < 731 ? "month" : "year";
        }
    }

    // One PostgreSQL snapshot prevents a posting between reads from splitting cards and previews.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardResponse summary(Period period, LocalDate from, LocalDate to, String requestedCurrency) {
        long userId = owner.id();
        var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
        var range = Range.resolve(period, LocalDate.now(ZoneId.of(settings.getTimezone())), from, to);
        var positions = effects.allPositions(userId);
        var currencies = new LinkedHashSet<String>();
        currencies.add(settings.getReportingCurrency());
        positions.forEach(p -> currencies.add(p.getAccount().getCurrency()));
        var portfolio = investments.valuation(false);
        var outstanding = debts.positions(userId, null);
        outstanding.forEach(d -> currencies.add(d.getCurrency()));
        portfolio.holdings().forEach(h -> currencies.add(h.currency()));
        var currency = requestedCurrency == null ? settings.getReportingCurrency() : requestedCurrency;
        if (!currencies.contains(currency)) throw new InvalidFieldException("currency");

        var accounts = new ArrayList<Balance>();
        BigDecimal assets = ZERO;
        BigDecimal liabilities = ZERO;
        for (var position : positions) {
            var account = position.getAccount();
            if (!currency.equals(account.getCurrency())) continue;
            var balance = position.getBalance();
            if (balance.signum() < 0) liabilities = liabilities.subtract(balance);
            else assets = assets.add(balance);
            accounts.add(new Balance(account.getId(), account.getName(), account.isArchived(),
                    decimal(balance), decimal(position.getProjectedBalance())));
        }

        for (var debt : outstanding) {
            if (!currency.equals(debt.getCurrency())) continue;
            if (debt.getBorrowed()) liabilities = liabilities.add(debt.getOutstanding());
            else assets = assets.add(debt.getOutstanding());
        }
        boolean priced = true;
        for (var holding : portfolio.holdings()) {
            if (!currency.equals(holding.currency())) continue;
            if (holding.value() == null) priced = false;
            else assets = assets.add(new BigDecimal(holding.value()));
        }

        var flows = aggregate(events.flows(userId, currency, range.from(), range.to(), range.grouping()));
        var totals = flows.totals();
        return new DashboardResponse(fx.summary(range.from(), range.to(), settings.getReportingCurrency(), fx.today(),
                        portfolio, positions, outstanding),
                currency, List.copyOf(currencies), range.from(), range.to(), range.grouping(),
                priced ? decimal(assets) : null, decimal(liabilities), priced ? decimal(assets.subtract(liabilities)) : null,
                decimal(totals.income), decimal(totals.expenses), decimal(totals.refunds), decimal(totals.netExpenses()),
                decimal(totals.income.subtract(totals.netExpenses())),
                flows.series().entrySet().stream().map(e -> new Bucket(e.getKey(), decimal(e.getValue().income),
                        decimal(e.getValue().netExpenses()))).toList(),
                flows.categories().stream().map(c -> new Category(c.id(), c.name(), decimal(c.totals().netExpenses()))).toList(),
                accounts, events.recent(userId, currency).stream().map(Activity::from).toList(),
                events.outstanding(userId, currency).stream().map(Activity::from).toList());
    }

    record Flows(Totals totals, Map<LocalDate, Totals> series, List<CategoryTotal> categories) {}

    static Flows aggregate(List<DashboardRepository.Flow> rows) {
        var totals = new Totals();
        var series = new TreeMap<LocalDate, Totals>();
        var categories = new LinkedHashMap<Long, CategoryTotal>();
        for (var row : rows) {
            totals.add(row);
            series.computeIfAbsent(row.getBucket(), ignored -> new Totals()).add(row);
            if (row.getKind() != TransactionKind.INCOME) {
                categories.computeIfAbsent(row.getCategoryId(), id -> new CategoryTotal(id, row.getName(), new Totals()))
                        .totals().add(row);
            }
        }
        var ordered = categories.values().stream()
                .sorted(Comparator.comparing((CategoryTotal c) -> c.totals().netExpenses()).reversed()).toList();
        return new Flows(totals, series, ordered);
    }

    record CategoryTotal(long id, String name, Totals totals) {}

    static class Totals {
        BigDecimal income = ZERO;
        BigDecimal expenses = ZERO;
        BigDecimal refunds = ZERO;

        void add(DashboardRepository.Flow row) {
            switch (row.getKind()) {
                case INCOME -> income = income.add(row.getAmount());
                case EXPENSE -> expenses = expenses.add(row.getAmount());
                case REFUND -> refunds = refunds.add(row.getAmount());
                default -> throw new IllegalArgumentException("Unexpected flow kind");
            }
        }

        BigDecimal netExpenses() {
            return expenses.subtract(refunds);
        }
    }
}
