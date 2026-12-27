package com.personalfinance.controller;

import com.personalfinance.enums.TransactionStatus;
import com.personalfinance.pojo.request.TransactionFilter;
import com.personalfinance.pojo.request.CreateTransactionRequest;
import com.personalfinance.pojo.request.RefundRequest;
import com.personalfinance.pojo.request.TransactionActionRequest;
import com.personalfinance.pojo.response.TransactionResponse;
import com.personalfinance.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transactions")
@ApiResponse(responseCode = "400", description = "Invalid input, key or pagination")
@ApiResponse(responseCode = "401", description = "Sign-in required")
@ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token")
@ApiResponse(responseCode = "404", description = "Resource unavailable to this owner")
public class TransactionController {
    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create income, expense, transfer or credit card repayment",
            description = "For INCOME and EXPENSE supply categoryId. For TRANSFER and CREDIT_CARD_REPAYMENT "
                    + "supply destinationAccountId instead. Use distinct active accounts, "
                    + "from an asset to another asset or to a same-currency card respectively. "
                    + "For FX transfers provide a positive destination-per-source rate or save a dated direct quote. "
                    + "Optional destinationAmount must equal the rounded credit. accountId and signedAmount "
                    + "describe the source. POSTED (default) requires actual date through today. UPCOMING requires "
                    + "expectedDate and PENDING accepts an optional expectedDate. Omit date until posting and omit version. "
                    + "Use a new UUID per operation. Retry an identical request with its original key.")
    @ApiResponse(responseCode = "201", description = "Created. Location points to the transaction.",
            headers = @io.swagger.v3.oas.annotations.headers.Header(name = "Location", schema = @Schema(type = "string")),
            content = @Content(schema = @Schema(implementation = TransactionResponse.class)))
    @ApiResponse(responseCode = "200", description = "Identical replay",
            content = @Content(schema = @Schema(implementation = TransactionResponse.class)))
    @ApiResponse(responseCode = "409", description = "Changed retry, archived resource or incompatible category, account type or currency")
    public ResponseEntity<TransactionResponse> create(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}") String key,
            @Valid @RequestBody CreateTransactionRequest request) {
        return created(service.create(UUID.fromString(key), request));
    }

    @PostMapping("/{id}/refunds")
    @Operation(summary = "Post a linked expense refund",
            description = "Supply current expense version, positive decimal string within the remaining amount, "
                    + "date from expense date through today and optional notes. Reuse the UUID only for identical retries. "
                    + "The account, currency and expense category are inherited. Void to correct a refund.")
    @ApiResponse(responseCode = "201", description = "Posted refund with Location",
            content = @Content(schema = @Schema(implementation = TransactionResponse.class)))
    @ApiResponse(responseCode = "200", description = "Identical replay",
            content = @Content(schema = @Schema(implementation = TransactionResponse.class)))
    @ApiResponse(responseCode = "409", description = "Ineligible expense, stale version, changed retry or excess amount")
    public ResponseEntity<TransactionResponse> refund(@PathVariable long id,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}") String key,
            @Valid @RequestBody RefundRequest request) {
        return created(service.refund(id, UUID.fromString(key), request));
    }

    private ResponseEntity<TransactionResponse> created(TransactionService.Creation result) {
        if (result.replay()) return ResponseEntity.ok(result.transaction());
        return ResponseEntity.created(URI.create("/api/v1/transactions/" + result.transaction().id()))
                .body(result.transaction());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atomically edit an upcoming, pending or posted transaction",
            description = "Supply current version, original type and replacement fields. Omit status. "
                    + "Identity, creation time and status are fixed. POSTED requires date through today and "
                    + "retains any prior expected date. Otherwise omit date and provide expectedDate for UPCOMING "
                    + "or optionally PENDING. Use active accounts and a matching active category or eligible pair. "
                    + "Only title and notes may change for refunded expenses. Refunds, openings and terminal entries are ineligible. Reload before resolving a version conflict.")
    @ApiResponse(responseCode = "409", description = "Stale version, ineligible status or unavailable selection")
    public TransactionResponse edit(@PathVariable long id, @Valid @RequestBody CreateTransactionRequest request) {
        return service.edit(id, request);
    }

    @PostMapping("/{id}/void")
    @Operation(summary = "Void a posted transaction using its current version",
            description = "Retains history and excludes every effect from actual and projected balances. "
                    + "Void active refunds before voiding their expense. Opening balances are ineligible.")
    @ApiResponse(responseCode = "409", description = "Stale version, ineligible event or active refunds")
    public TransactionResponse voidTransaction(@PathVariable long id, @Valid @RequestBody TransactionActionRequest request) {
        return service.transition(id, request, TransactionStatus.VOIDED);
    }

    @PostMapping("/{id}/post")
    @Operation(summary = "Post UPCOMING or PENDING with current version and actual date from opening through today")
    @ApiResponse(responseCode = "409", description = "Stale version, ineligible status or unavailable selection")
    public TransactionResponse post(@PathVariable long id, @Valid @RequestBody TransactionActionRequest request) {
        return service.transition(id, request, TransactionStatus.POSTED);
    }

    @PostMapping("/{id}/mark-pending")
    @Operation(summary = "Mark UPCOMING as PENDING with current version only")
    @ApiResponse(responseCode = "409", description = "Stale version or ineligible status")
    public TransactionResponse markPending(@PathVariable long id, @Valid @RequestBody TransactionActionRequest request) {
        return service.transition(id, request, TransactionStatus.PENDING);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel UPCOMING or PENDING with current version only")
    @ApiResponse(responseCode = "409", description = "Stale version or ineligible status")
    public TransactionResponse cancel(@PathVariable long id, @Valid @RequestBody TransactionActionRequest request) {
        return service.transition(id, request, TransactionStatus.CANCELLED);
    }

    @GetMapping
    @Operation(summary = "Search owned transaction history",
            description = "Literal search over title and notes. Inclusive from/to dates. Repeat accountId, categoryId, "
                    + "type, status or tagId for alternatives. Sort by date (default), amount or createdAt with direction desc (default) or asc.")
    @Parameter(name = "search", in = ParameterIn.QUERY, description = "Literal title or notes substring")
    @Parameter(name = "from", in = ParameterIn.QUERY, description = "Inclusive YYYY-MM-DD")
    @Parameter(name = "to", in = ParameterIn.QUERY, description = "Inclusive YYYY-MM-DD")
    @Parameter(name = "accountId", in = ParameterIn.QUERY, description = "Either account, repeat for alternatives")
    @Parameter(name = "categoryId", in = ParameterIn.QUERY, description = "Category, repeat for alternatives")
    @Parameter(name = "type", in = ParameterIn.QUERY, description = "Transaction kind, repeat for alternatives")
    @Parameter(name = "status", in = ParameterIn.QUERY, description = "Lifecycle status, repeat for alternatives")
    @Parameter(name = "tagId", in = ParameterIn.QUERY, description = "Tag, repeat for alternatives")
    @Parameter(name = "sort", in = ParameterIn.QUERY, description = "date, amount or createdAt")
    @Parameter(name = "direction", in = ParameterIn.QUERY, description = "asc or desc")
    public TransactionResponse.History list(
            @RequestParam(defaultValue = "0") @Min(0) @Max(Integer.MAX_VALUE / 100) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        return service.history(PageRequest.of(page, size), TransactionFilter.parse(params));
    }

    @GetMapping("/{id}")
    public TransactionResponse get(@PathVariable long id) {
        return service.get(id);
    }
}
