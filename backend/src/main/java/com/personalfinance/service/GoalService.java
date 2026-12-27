package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.GoalEntry;
import com.personalfinance.model.SavingsGoal;
import com.personalfinance.pojo.request.PlanRequest;
import com.personalfinance.pojo.response.GoalResponse;
import com.personalfinance.repository.GoalEntryRepository;
import com.personalfinance.repository.GoalRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
@Transactional
public class GoalService {
    private final AuthenticatedUser owner;
    private final UserPreferencesRepository preferences;
    private final GoalRepository goals;
    private final GoalEntryRepository entries;

    public GoalService(AuthenticatedUser owner, UserPreferencesRepository preferences, GoalRepository goals,
                       GoalEntryRepository entries) {
        this.owner = owner;
        this.preferences = preferences;
        this.goals = goals;
        this.entries = entries;
    }

    public record Creation<T>(T result, boolean created) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public GoalResponse detail(long id) {
        long userId = owner.id();
        var goal = goals.findByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        return GoalResponse.from(goal, saved(userId, id));
    }

    @Transactional(readOnly = true)
    public GoalResponse.Overview list(boolean archived, Pageable page) {
        var result = goals.list(owner.id(), archived, page);
        var items = result.stream().map(row -> GoalResponse.from(row.getGoal(), row.getSaved())).toList();
        return new GoalResponse.Overview(items, page.getPageNumber(), page.getPageSize(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public GoalResponse.History history(long id, Pageable page) {
        long userId = owner.id();
        goals.findByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        var result = entries.findByUserIdAndGoalIdOrderByEntryDateDescIdDesc(userId, id, page);
        return new GoalResponse.History(result.stream().map(GoalResponse.Entry::from).toList(),
                page.getPageNumber(), page.getPageSize(), result.getTotalElements());
    }

    private BigDecimal saved(long userId, long id) {
        return goals.saved(userId, id).orElse(BigDecimal.ZERO);
    }

    private SavingsGoal active(long userId, long id, Long version) {
        if (version == null) throw new InvalidFieldException("version");
        var goal = goals.findLockedByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        if (goal.isArchived() || goal.getVersion() != version) throw new BusinessConflictException();
        return goal;
    }

    private void validateDate(LocalDate date) {
        if (date != null && (date.getYear() < 1 || date.getYear() > 9999)) throw new InvalidFieldException("date");
    }

    public Creation<GoalResponse> create(UUID key, PlanRequest.Goal request) {
        long userId = owner.id();
        if (request.version() != null) throw new InvalidFieldException("version");
        validateDate(request.targetDate());
        var settings = preferences.findByUserId(userId).orElseThrow(ResourceNotFoundException::new);
        // A NUL separator cannot occur in either validated text field.
        var fingerprint = RequestFingerprint.digest(String.join("\0", request.name().strip(),
                request.description() == null ? "" : request.description(),
                new BigDecimal(request.amount()).stripTrailingZeros().toPlainString(), String.valueOf(request.targetDate())));
        var prior = goals.findByUserIdAndOperationId(userId, key);
        if (prior.isPresent()) {
            var goal = prior.get();
            if (!goal.getRequestFingerprint().equals(fingerprint)) throw new BusinessConflictException();
            return new Creation<>(GoalResponse.from(goal, saved(userId, goal.getId())), false);
        }
        var currency = settings.getReportingCurrency();
        var goal = goals.save(new SavingsGoal(userId, currency, key, fingerprint, request.name().strip(),
                request.description(), PlanRequest.positive(request.amount(), currency), request.targetDate()));
        return new Creation<>(GoalResponse.from(goal, BigDecimal.ZERO), true);
    }

    public GoalResponse edit(long id, PlanRequest.Goal request) {
        long userId = owner.id();
        var goal = active(userId, id, request.version());
        validateDate(request.targetDate());
        goal.revise(request.name().strip(), request.description(), PlanRequest.positive(request.amount(), goal.getCurrency()),
                request.targetDate());
        return GoalResponse.from(goal, saved(userId, id));
    }

    public GoalResponse archive(long id, long version) {
        long userId = owner.id();
        var goal = active(userId, id, version);
        goal.archive();
        return GoalResponse.from(goal, saved(userId, id));
    }

    public Creation<GoalResponse.Entry> record(long id, UUID key, PlanRequest.Entry request) {
        long userId = owner.id();
        // Acquire the goal lock before reading history. A waiting withdrawal sees the committed winner.
        var goal = goals.findLockedByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        var amount = PlanRequest.positive(request.amount(), goal.getCurrency());
        var prior = entries.findByUserIdAndOperationId(userId, key);
        if (prior.isPresent()) {
            var entry = prior.get();
            if (entry.getGoalId() != id || !entry.getKind().equals(request.kind())
                    || !entry.getEntryDate().equals(request.date()) || entry.getAmount().compareTo(amount) != 0) {
                throw new BusinessConflictException();
            }
            return new Creation<>(GoalResponse.Entry.from(entry), false);
        }
        if (goal.isArchived() || goal.getVersion() != request.version()) throw new BusinessConflictException();
        validateDate(request.date());
        var settings = preferences.findById(userId).orElseThrow(ResourceNotFoundException::new);
        if (request.date().isAfter(LocalDate.now(ZoneId.of(settings.getTimezone())))) throw new InvalidFieldException("date");
        if ("WITHDRAWAL".equals(request.kind()) && amount.compareTo(saved(userId, id)) > 0) {
            throw new BusinessConflictException();
        }
        goal.recordEntry();
        try {
            var entry = entries.save(new GoalEntry(userId, id, request.kind(), amount, request.date(), key));
            return new Creation<>(GoalResponse.Entry.from(entry), true);
        } catch (DataIntegrityViolationException duplicateKey) {
            throw new BusinessConflictException();
        }
    }
}
