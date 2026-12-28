package com.personalfinance.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class AutomationJob {
    private final RecurringService rules;
    private final ReminderService reminders;

    public AutomationJob(RecurringService rules, ReminderService reminders) {
        this.rules = rules;
        this.reminders = reminders;
    }

    @Scheduled(initialDelayString = "${automation.delay:60000}", fixedDelayString = "${automation.delay:60000}")
    public void run() {
        for (int i = 0; i < 50; i++) {
            try {
                if (!rules.generateNext()) break;
            } catch (RecurringService.Blocked error) {
                rules.defer(error);
            }
        }
        for (int i = 0; i < 20; i++) {
            if (!reminders.scanNext()) break;
        }
    }
}
