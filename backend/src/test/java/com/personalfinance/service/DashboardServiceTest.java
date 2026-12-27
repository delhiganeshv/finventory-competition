package com.personalfinance.service;

import com.personalfinance.service.DashboardService.Range;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static com.personalfinance.service.DashboardService.Period.*;
import static org.assertj.core.api.Assertions.assertThat;

class DashboardServiceTest {
    @Test
    void calendarPeriodsIncludeLeapDayAndCrossYearBoundaries() {
        var january = LocalDate.of(2024, 1, 1);
        var leapDay = LocalDate.of(2024, 2, 29);
        assertThat(Range.resolve(PREVIOUS_MONTH, january, null, null))
                .isEqualTo(new Range(january.minusMonths(1), january.minusDays(1)));
        assertThat(Range.resolve(CURRENT_MONTH, leapDay, null, null))
                .isEqualTo(new Range(leapDay.withDayOfMonth(1), leapDay));
        var year = Range.resolve(CURRENT_YEAR, leapDay, null, null);
        assertThat(year).isEqualTo(new Range(january, LocalDate.of(2024, 12, 31)));
        assertThat(year.grouping()).isEqualTo("month");
        assertThat(Range.resolve(CUSTOM, january, leapDay, leapDay).grouping()).isEqualTo("day");
        assertThat(Range.resolve(CUSTOM, january, january, january.plusYears(3)).grouping()).isEqualTo("year");
    }
}
