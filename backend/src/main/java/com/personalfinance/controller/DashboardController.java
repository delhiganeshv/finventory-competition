package com.personalfinance.controller;

import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.pojo.response.DashboardResponse;
import com.personalfinance.service.DashboardService;
import com.personalfinance.service.ReportService;
import com.personalfinance.pojo.response.ReportResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Set;

@RestController
@RequestMapping("/api/v1")
public class DashboardController {
    private final DashboardService service;

    private final ReportService reports;

    public DashboardController(DashboardService service, ReportService reports) {
        this.reports = reports;
        this.service = service;
    }

    @GetMapping(value = "/dashboard", produces = "application/json")
    @Operation(summary = "Current account positions, activity and posted period totals in one original currency",
            description = "Default CURRENT_MONTH in owner timezone. CUSTOM requires inclusive from and to. "
                    + "Currency defaults to reporting currency. Positions, latest five postings and outstanding plans ignore dates.")
    @ApiResponse(responseCode = "200", description = "Owner dashboard snapshot", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid period, dates, currency or query parameters")
    @ApiResponse(responseCode = "401", description = "Sign-in required")
    @ApiResponse(responseCode = "404", description = "Preferences unavailable")
    public DashboardResponse summary(@RequestParam(required = false) DashboardService.Period period,
                                     @RequestParam(required = false) LocalDate from,
                                     @RequestParam(required = false) LocalDate to,
                                     @RequestParam(required = false) String currency,
                                     @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        validate(params);
        return service.summary(period == null ? DashboardService.Period.CURRENT_MONTH : period, from, to, currency);
    }

    @GetMapping(value = "/reports", produces = "application/json")
    @Operation(summary = "Posted cash flow, monthly trends, category shares and monthly budget performance",
            description = "Defaults to CURRENT_MONTH in owner timezone and reporting currency. CUSTOM requires inclusive "
                    + "from and to. Each overlapping budget uses its entire calendar month. Shares require positive net expenses.")
    @ApiResponse(responseCode = "200", description = "Owner report snapshot", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid period, dates, currency or query parameters")
    @ApiResponse(responseCode = "401", description = "Sign-in required")
    @ApiResponse(responseCode = "404", description = "Preferences unavailable")
    public ReportResponse report(@RequestParam(required = false) DashboardService.Period period,
                                 @RequestParam(required = false) LocalDate from,
                                 @RequestParam(required = false) LocalDate to,
                                 @RequestParam(required = false) String currency,
                                 @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        validate(params);
        return reports.report(period == null ? DashboardService.Period.CURRENT_MONTH : period, from, to, currency);
    }

    private static void validate(MultiValueMap<String, String> params) {
        var allowed = Set.of("period", "from", "to", "currency");
        params.forEach((key, values) -> {
            if (!allowed.contains(key) || values.size() != 1 || values.getFirst().isBlank()) {
                throw new InvalidFieldException("query");
            }
        });
    }
}
