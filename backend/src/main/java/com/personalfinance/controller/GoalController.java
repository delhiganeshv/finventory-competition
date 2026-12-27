package com.personalfinance.controller;

import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.pojo.request.PlanRequest;
import com.personalfinance.pojo.response.GoalResponse;
import com.personalfinance.service.GoalService;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/goals")
@ApiResponse(responseCode = "400", description = "Invalid input, operation key or pagination")
@ApiResponse(responseCode = "401", description = "Sign-in required")
@ApiResponse(responseCode = "403", description = "Invalid CSRF token")
@ApiResponse(responseCode = "404", description = "Goal unavailable to this owner")
@ApiResponse(responseCode = "409", description = "Stale version, archived goal, changed retry or insufficient savings")
public class GoalController {
    private final GoalService service;

    public GoalController(GoalService service) {
        this.service = service;
    }

    private void filters(MultiValueMap<String, String> params, Set<String> allowed) {
        params.forEach((key, values) -> {
            if (!allowed.contains(key) || values.size() != 1 || values.getFirst().isBlank()) {
                throw new InvalidFieldException("query");
            }
        });
    }

    @GetMapping
    @Operation(summary = "Savings goals in name and ID order, including derived progress")
    public GoalResponse.Overview list(@RequestParam(defaultValue = "false") @Pattern(regexp = "true|false") String archived,
            @RequestParam(defaultValue = "0") @Min(0) @Max(21474836) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        filters(params, Set.of("archived", "page", "size"));
        return service.list(Boolean.parseBoolean(archived), PageRequest.of(page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read goal details, progress and current version")
    public GoalResponse detail(@PathVariable long id) {
        return service.detail(id);
    }

    @GetMapping("/{id}/entries")
    @Operation(summary = "Virtual savings history by descending business date and ID, including archived goals")
    public GoalResponse.History history(@PathVariable long id,
            @RequestParam(defaultValue = "0") @Min(0) @Max(21474836) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        filters(params, Set.of("page", "size"));
        return service.history(id, PageRequest.of(page, size));
    }

    @PostMapping
    @Operation(summary = "Create a virtual savings goal in reporting currency. Supply a new UUID and omit version.")
    @ApiResponse(responseCode = "201", description = "Goal created", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Identical retry", useReturnTypeSchema = true)
    public ResponseEntity<GoalResponse> create(@RequestHeader("Idempotency-Key") UUID key,
                                                @Valid @RequestBody PlanRequest.Goal request) {
        var result = service.create(key, request);
        return result.created() ? ResponseEntity.created(URI.create("/api/v1/goals/" + result.result().id()))
                .body(result.result()) : ResponseEntity.ok(result.result());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace goal details and target using the current version")
    public GoalResponse edit(@PathVariable long id, @Valid @RequestBody PlanRequest.Goal request) {
        return service.edit(id, request);
    }

    @PostMapping("/{id}/archive")
    @Operation(summary = "Permanently close the goal to changes and retain history")
    public GoalResponse archive(@PathVariable long id, @Valid @RequestBody PlanRequest.Version request) {
        return service.archive(id, request.version());
    }

    @PostMapping("/{id}/entries")
    @Operation(summary = "Allocate or withdraw virtual savings using a new UUID, current version and date through today")
    @ApiResponse(responseCode = "201", description = "Entry recorded", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Identical retry", useReturnTypeSchema = true)
    public ResponseEntity<GoalResponse.Entry> record(@PathVariable long id, @RequestHeader("Idempotency-Key") UUID key,
                                                       @Valid @RequestBody PlanRequest.Entry request) {
        var result = service.record(id, key, request);
        return result.created() ? ResponseEntity.created(URI.create("/api/v1/goals/" + id + "/entries/" + result.result().id()))
                .body(result.result()) : ResponseEntity.ok(result.result());
    }
}
