package com.personalfinance.controller;

import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.pojo.request.PlanRequest;
import com.personalfinance.pojo.response.BudgetResponse;
import com.personalfinance.service.BudgetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/budgets")
@ApiResponse(responseCode = "400", description = "Invalid month, amount, version or query")
@ApiResponse(responseCode = "401", description = "Sign-in required")
@ApiResponse(responseCode = "403", description = "Invalid CSRF token")
@ApiResponse(responseCode = "404", description = "Budget or category unavailable to this owner")
@ApiResponse(responseCode = "409", description = "Duplicate scope, stale version or ineligible category")
public class BudgetController {
    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Monthly limits with posted spending less refunds in each limit's original currency")
    public BudgetResponse.BudgetPage list(@RequestParam @Pattern(regexp = PlanRequest.MONTH) String month,
            @RequestParam(defaultValue = "0") @Min(0) @Max(Integer.MAX_VALUE / 100) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        var allowed = Set.of("month", "page", "size");
        params.forEach((field, values) -> {
            if (!allowed.contains(field) || values.size() != 1 || values.getFirst().isBlank()) {
                throw new InvalidFieldException("query");
            }
        });
        return service.month(month, PageRequest.of(page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read a budget with current usage")
    public BudgetResponse detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PostMapping
    @Operation(summary = "Create a monthly limit in reporting currency. Omit categoryId for overall and omit version.")
    @ApiResponse(responseCode = "201", description = "Created monthly budget", useReturnTypeSchema = true)
    public ResponseEntity<BudgetResponse> create(@Valid @RequestBody PlanRequest.Budget request) {
        var result = service.save(null, request);
        return ResponseEntity.created(URI.create("/api/v1/budgets/" + result.id())).body(result);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace month, scope and limit with the current version")
    public BudgetResponse edit(@PathVariable long id, @Valid @RequestBody PlanRequest.Budget request) {
        return service.save(id, request);
    }

    @DeleteMapping("/{id}")
    @ApiResponse(responseCode = "204", description = "Budget deleted")
    public ResponseEntity<Void> delete(@PathVariable long id, @RequestParam @PositiveOrZero long version) {
        service.delete(id, version);
        return ResponseEntity.noContent().build();
    }
}
