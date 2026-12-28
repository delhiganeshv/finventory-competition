package com.personalfinance.service;

import com.personalfinance.enums.CategoryType;
import com.personalfinance.exception.*;
import com.personalfinance.model.Budget;
import com.personalfinance.pojo.request.PlanRequest;
import com.personalfinance.pojo.response.BudgetResponse;
import com.personalfinance.repository.BudgetRepository;
import com.personalfinance.repository.DashboardRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;

import static com.personalfinance.pojo.response.AccountResponse.decimal;

@Service
@Transactional
public class BudgetService {
    private final AuthenticatedUser owner;
    private final UserPreferencesRepository preferences;
    private final CategoryWriteGuard categories;
    private final BudgetRepository budgets;
    private final DashboardRepository events;

    public BudgetService(AuthenticatedUser owner, UserPreferencesRepository preferences, CategoryWriteGuard categories,
                         BudgetRepository budgets, DashboardRepository events) {
        this.owner = owner;
        this.preferences = preferences;
        this.categories = categories;
        this.budgets = budgets;
        this.events = events;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BudgetResponse.BudgetPage month(String value, Pageable page) {
        return month(owner.id(), value, page);
    }

    BudgetResponse.BudgetPage month(long userId, String value, Pageable page) {
        var month = YearMonth.parse(value);
        var limits = budgets.monthly(userId, month.atDay(1), page);
        var spending = new HashMap<String, Map<Long, DashboardService.Totals>>();
        var items = limits.stream().map(limit -> response(limit, spending.computeIfAbsent(limit.getCurrency(),
                currency -> totals(userId, month, currency)))).toList();
        return new BudgetResponse.BudgetPage(items, page.getPageNumber(), page.getPageSize(), limits.getTotalElements());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BudgetResponse detail(long id) {
        long userId = owner.id();
        var budget = budgets.findByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        return response(budget, totals(userId, YearMonth.from(budget.getMonthStart()), budget.getCurrency()));
    }

    private Map<Long, DashboardService.Totals> totals(long userId, YearMonth month, String currency) {
        var totals = new HashMap<Long, DashboardService.Totals>();
        for (var flow : events.flows(userId, currency, month.atDay(1), month.atEndOfMonth(), "month")) {
            accumulate(totals, flow);
        }
        return totals;
    }

    // The null key is the independent overall limit, even when category limits overlap it.
    static void accumulate(Map<Long, DashboardService.Totals> totals, DashboardRepository.Flow flow) {
        totals.computeIfAbsent(null, ignored -> new DashboardService.Totals()).add(flow);
        totals.computeIfAbsent(flow.getCategoryId(), ignored -> new DashboardService.Totals()).add(flow);
    }

    static BudgetResponse response(Budget budget, Map<Long, DashboardService.Totals> totals) {
        var category = budget.getCategory();
        Long categoryId = category == null ? null : category.getId();
        String label = category == null ? null : category.getName();
        if (category != null && category.getParent() != null) label = category.getParent().getName() + " / " + label;
        var used = totals.containsKey(categoryId) ? totals.get(categoryId).netExpenses() : BigDecimal.ZERO;
        var amount = budget.getAmount();
        return new BudgetResponse(budget.getId(), budget.getVersion(), YearMonth.from(budget.getMonthStart()).toString(),
                categoryId, label, budget.getCurrency(), decimal(amount), decimal(used), decimal(amount.subtract(used)),
                decimal(used.subtract(amount).max(BigDecimal.ZERO)), BudgetResponse.percentage(used, amount));
    }

    private Budget current(long userId, long id, long version) {
        var budget = budgets.findLockedByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        if (budget.getVersion() != version) throw new BusinessConflictException();
        return budget;
    }

    public BudgetResponse save(Long id, PlanRequest.Budget request) {
        long userId = owner.id();
        if ((id == null) != (request.version() == null)) throw new InvalidFieldException("version");
        var budget = id == null ? null : current(userId, id, request.version());
        var currency = budget == null ? preferences.findById(userId).orElseThrow(ResourceNotFoundException::new)
                .getReportingCurrency() : budget.getCurrency();
        var month = YearMonth.parse(request.month());
        var amount = PlanRequest.positive(request.amount(), currency);
        var category = request.categoryId() == null ? null : categories.lockActive(request.categoryId(), CategoryType.EXPENSE);
        if (budget == null) budget = new Budget(userId, currency, month.atDay(1), category, amount);
        else budget.revise(month.atDay(1), category, amount);
        try {
            budgets.saveAndFlush(budget);
        } catch (DataIntegrityViolationException failure) {
            if (failure.getMostSpecificCause() instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new BusinessConflictException();
            }
            throw failure;
        }
        return response(budget, totals(userId, month, currency));
    }

    public void delete(long id, long version) {
        budgets.delete(current(owner.id(), id, version));
    }
}
