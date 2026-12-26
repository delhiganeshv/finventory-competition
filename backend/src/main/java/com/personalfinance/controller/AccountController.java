package com.personalfinance.controller;

import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.pojo.request.AccountVersion;
import com.personalfinance.pojo.request.CreateAccountRequest;
import com.personalfinance.pojo.request.EditAccountRequest;
import com.personalfinance.pojo.request.OpeningBalanceRequest;
import com.personalfinance.pojo.response.AccountResponse;
import com.personalfinance.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounts")
@ApiResponse(responseCode = "400", description = "Invalid account input, key or pagination")
@ApiResponse(responseCode = "401", description = "Sign-in required")
@ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token")
@ApiResponse(responseCode = "404", description = "Account unavailable to this owner")
@ApiResponse(responseCode = "409", description = "Changed retry, stale version or incompatible account state")
public class AccountController {
    // PageRequest offsets must fit JPA's int firstResult even at the maximum size.
    private static final int MAX_PAGE = Integer.MAX_VALUE / 100;
    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create an account and posted opening atomically",
            description = "Supply a new UUID per operation. Retry the same normalized request explicitly with its original key.")
    @ApiResponse(responseCode = "201", description = "Created. Location points to the new account.",
            headers = @io.swagger.v3.oas.annotations.headers.Header(name = "Location", schema = @Schema(type = "string")),
            content = @Content(schema = @Schema(implementation = AccountResponse.class)))
    @ApiResponse(responseCode = "200", description = "Replay returns the current account without additional effects.",
            content = @Content(schema = @Schema(implementation = AccountResponse.class)))
    @ApiResponse(responseCode = "409", description = "BUSINESS_CONFLICT for the same key and changed normalized inputs")
    public ResponseEntity<AccountResponse> create(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}") String key,
            @Valid @RequestBody CreateAccountRequest request) {
        var result = service.create(UUID.fromString(key), request);
        if (result.replay()) return ResponseEntity.ok(result.account());
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + result.account().id())).body(result.account());
    }

    @GetMapping
    @Operation(summary = "List accounts by ascending ID with full currency totals including archived positions")
    public AccountResponse.Overview list(@RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page,
                                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                         @RequestParam(defaultValue = "false") @Pattern(regexp = "true|false") String archived,
                                         @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        validate(params, Set.of("page", "size", "archived"));
        return service.list(Boolean.parseBoolean(archived), PageRequest.of(page, size));
    }

    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    public AccountResponse edit(@PathVariable long id, @Valid @RequestBody EditAccountRequest request) {
        return service.edit(id, request);
    }

    @PutMapping("/{id}/opening-balance")
    @Operation(summary = "Correct the signed opening and date before ordinary history exists")
    public AccountResponse correct(@PathVariable long id, @Valid @RequestBody OpeningBalanceRequest request) {
        return service.correct(id, request);
    }

    @PostMapping("/{id}/archive")
    public AccountResponse archive(@PathVariable long id, @Valid @RequestBody AccountVersion request) {
        return service.setArchived(id, request.version(), true);
    }

    @PostMapping("/{id}/restore")
    public AccountResponse restore(@PathVariable long id, @Valid @RequestBody AccountVersion request) {
        return service.setArchived(id, request.version(), false);
    }

    @GetMapping("/{id}/transactions")
    @Operation(summary = "Account effects ordered by descending transaction date, then descending event ID")
    public AccountResponse.History history(@PathVariable long id,
                                           @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page,
                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                           @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        validate(params, Set.of("page", "size"));
        return service.history(id, PageRequest.of(page, size));
    }

    private static void validate(MultiValueMap<String, String> params, Set<String> allowed) {
        params.forEach((field, values) -> {
            if (!allowed.contains(field) || values.size() != 1 || values.getFirst().isBlank()) {
                throw new InvalidFieldException("query");
            }
        });
    }
}
