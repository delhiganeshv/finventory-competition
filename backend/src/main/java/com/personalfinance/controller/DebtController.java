package com.personalfinance.controller;

import com.personalfinance.pojo.request.DebtRequest.*;
import com.personalfinance.service.DebtService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/debts")
public class DebtController {
    private final DebtService debts;

    public DebtController(DebtService debts) {
        this.debts = debts;
    }

    @GetMapping
    public DebtService.Book list() {
        return debts.list();
    }

    @PostMapping
    public ResponseEntity<Map<String, Long>> create(@RequestHeader("Idempotency-Key") UUID key,
                                                   @Valid @RequestBody Opening request) {
        return result(debts.create(key, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> update(@PathVariable long id, @Valid @RequestBody Details details) {
        debts.update(id, details);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/settlements")
    public ResponseEntity<Map<String, Long>> settle(@PathVariable long id, @RequestHeader("Idempotency-Key") UUID key,
                                                   @Valid @RequestBody Payment payment) {
        return result(debts.settleDebt(id, key, payment));
    }

    private ResponseEntity<Map<String, Long>> result(DebtService.Execution posting) {
        var body = Map.of("id", posting.id(), "transactionId", posting.transactionId());
        return posting.created() ? ResponseEntity.created(URI.create("/api/v1/transactions/" + posting.transactionId())).body(body)
                : ResponseEntity.ok(body);
    }
}
