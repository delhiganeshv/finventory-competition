package com.personalfinance.controller;

import com.personalfinance.pojo.request.RuleRequest;
import com.personalfinance.service.RecurringService;
import com.personalfinance.service.ReminderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AutomationController {
    private final RecurringService rules;
    private final ReminderService reminders;

    public AutomationController(RecurringService rules, ReminderService reminders) {
        this.rules = rules;
        this.reminders = reminders;
    }

    @GetMapping("/recurring")
    public RecurringService.Calendar calendar() { return rules.calendar(); }

    @PostMapping("/recurring")
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringService.Rule create(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}") String key,
            @Valid @RequestBody RuleRequest request) {
        return rules.save(null, request, UUID.fromString(key));
    }

    @PutMapping("/recurring/{id}")
    public RecurringService.Rule edit(@PathVariable @Positive long id, @Valid @RequestBody RuleRequest request) {
        return rules.save(id, request, null);
    }

    public record Change(@NotNull @PositiveOrZero Long version,
                         @NotNull @Pattern(regexp = "ACTIVE|PAUSED|COMPLETED") String state) {}

    @PostMapping("/recurring/{id}/state")
    public RecurringService.Rule change(@PathVariable @Positive long id, @Valid @RequestBody Change request) {
        return rules.change(id, request.version(), request.state());
    }

    @GetMapping("/recurring/{id}/history")
    public List<RecurringService.Payment> history(@PathVariable @Positive long id,
                                                 @RequestParam(defaultValue = "0") @Min(0) int page) {
        return rules.history(id, page);
    }

    @GetMapping("/notifications")
    public ReminderService.Inbox inbox(@RequestParam(defaultValue = "0") @Min(0) int page) {
        return reminders.inbox(page);
    }

    @PutMapping("/notifications/settings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void configure(@Valid @RequestBody ReminderService.Settings settings) {
        reminders.configure(settings);
    }

    @PostMapping("/notifications/refresh")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void refresh() { reminders.refresh(); }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable @Positive long id) { reminders.mark(id, false); }

    @DeleteMapping("/notifications/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@PathVariable @Positive long id) { reminders.mark(id, true); }

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll() { reminders.readAll(); }
}
