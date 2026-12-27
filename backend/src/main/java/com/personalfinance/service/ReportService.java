package com.personalfinance.service;

import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.pojo.response.BudgetResponse;
import com.personalfinance.pojo.response.DashboardResponse.Bucket;
import com.personalfinance.pojo.response.ReportResponse;
import com.personalfinance.repository.BudgetRepository;
import com.personalfinance.repository.AccountEffectRepository;
import com.personalfinance.repository.DebtRepository;
import com.personalfinance.repository.DashboardRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import com.personalfinance.service.DashboardService.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

@Service
public class ReportService {
    private final InvestmentService investments;
    private final CurrencyService fx;
    private final AuthenticatedUser owner;
    private final UserPreferencesRepository preferences;
    private final AccountEffectRepository accounts;
    private final DebtRepository debts;
    private final DashboardRepository events;
    private final BudgetRepository budgets;

    public ReportService(AuthenticatedUser owner, UserPreferencesRepository preferences, AccountEffectRepository accounts,
                         DashboardRepository events, BudgetRepository budgets, CurrencyService fx, InvestmentService investments,
                         DebtRepository debts) {
        this.debts = debts;
        this.investments = investments;
        this.fx = fx;
        this.owner = owner;
        this.preferences = preferences;
        this.accounts = accounts;
        this.events = events;
        this.budgets = budgets;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReportResponse report(Period period, LocalDate from, LocalDate to, String requestedCurrency) {
        long userId = owner.id();
        var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
        var range = Range.resolve(period, LocalDate.now(ZoneId.of(settings.getTimezone())), from, to);
        var first = range.from().withDayOfMonth(1);
        var last = YearMonth.from(range.to()).atEndOfMonth();
        var currencies = new LinkedHashSet<String>();
        currencies.add(settings.getReportingCurrency());
        var positions = accounts.allPositions(userId);
        var outstanding = debts.positions(userId, null);
        positions.forEach(p -> currencies.add(p.getAccount().getCurrency()));
        outstanding.forEach(d -> currencies.add(d.getCurrency()));
        currencies.addAll(budgets.currencies(userId, first, last));
        var portfolio = investments.valuation(false);
        portfolio.holdings().forEach(h -> currencies.add(h.currency()));
        var currency = requestedCurrency == null ? settings.getReportingCurrency() : requestedCurrency;
        if (!currencies.contains(currency)) throw new InvalidFieldException("currency");

        var rows = events.flows(userId, currency, range.from(), range.to(), "month");
        var flows = DashboardService.aggregate(rows);
        var totals = flows.totals();
        var net = totals.netExpenses();
        var series = new ArrayList<Bucket>();
        for (var month = first; !month.isAfter(last); month = month.plusMonths(1)) {
            var bucket = flows.series().getOrDefault(month, new Totals());
            series.add(new Bucket(month, decimal(bucket.income), decimal(bucket.netExpenses())));
        }
        var categories = flows.categories().stream().map(category -> {
            var used = category.totals().netExpenses();
            return new ReportResponse.Category(category.id(), category.name(), decimal(used),
                    net.signum() > 0 ? BudgetResponse.percentage(used, net) : null);
        }).toList();

        var limits = budgets.performance(userId, currency, first, last);
        // Partial endpoints affect only the period figures. Plans always compare full calendar months.
        if (!limits.isEmpty() && (!first.equals(range.from()) || !last.equals(range.to()))) {
            rows = events.flows(userId, currency, first, last, "month");
        }
        var usage = new HashMap<LocalDate, Map<Long, Totals>>();
        for (var row : rows) {
            BudgetService.accumulate(usage.computeIfAbsent(row.getBucket(), ignored -> new HashMap<>()), row);
        }
        var performance = limits.stream().map(limit -> BudgetService.response(limit,
                usage.getOrDefault(limit.getMonthStart(), Collections.emptyMap()))).toList();
        return new ReportResponse(fx.summary(range.from(), range.to(), settings.getReportingCurrency(), fx.today(),
                        portfolio, positions, outstanding),
                currency, List.copyOf(currencies), range.from(), range.to(),
                decimal(totals.income), decimal(totals.expenses), decimal(totals.refunds), decimal(net),
                decimal(totals.income.subtract(net)), series, categories, performance);
    }
}
