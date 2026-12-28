package com.personalfinance.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static com.personalfinance.pojo.request.RuleRequest.Frequency.*;
import static org.assertj.core.api.Assertions.assertThat;

class RecurrenceCalendarTest {
    @Test
    void followsTheOriginalCalendarAcrossShortMonthsAndLeapYears() {
        var leap = LocalDate.of(2024, 2, 29);
        assertThat(RecurringService.following(leap, leap, DAILY)).isEqualTo("2024-03-01");
        assertThat(RecurringService.following(leap, leap, WEEKLY)).isEqualTo("2024-03-07");
        assertThat(RecurringService.following(leap, leap, YEARLY)).isEqualTo("2025-02-28");
        assertThat(RecurringService.following(leap, LocalDate.of(2027, 2, 28), YEARLY)).isEqualTo("2028-02-29");
        var start = LocalDate.of(2024, 1, 31);
        assertThat(RecurringService.following(start, start, MONTHLY)).isEqualTo(leap);
        assertThat(RecurringService.following(start, leap, MONTHLY)).isEqualTo("2024-03-31");
    }
}
