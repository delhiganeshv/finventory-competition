package com.personalfinance.controller;

import com.personalfinance.pojo.request.MarketRequest.*;
import com.personalfinance.pojo.response.Portfolio;
import com.personalfinance.service.CurrencyService;
import com.personalfinance.service.InvestmentService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class InvestmentController {
    private final InvestmentService investments;
    private final CurrencyService currency;

    public InvestmentController(InvestmentService investments, CurrencyService currency) {
        this.investments = investments;
        this.currency = currency;
    }

    @GetMapping("/exchange-rates")
    @Operation(summary = "Manual destination units per source unit, newest effective dates first")
    public List<Quote> rates() {
        return currency.rates();
    }

    @PutMapping("/exchange-rates")
    @Operation(summary = "Set or correct the observation for one ordered pair and day")
    public Quote rate(@Valid @RequestBody Quote request) {
        return currency.save(request);
    }

    @GetMapping("/investments")
    @Operation(summary = "Portfolio in reporting currency with original positions and history")
    public Portfolio overview() {
        return investments.portfolio();
    }

    @PostMapping("/investments")
    public ResponseEntity<Map<String, Long>> create(@Valid @RequestBody Asset request) {
        long id = investments.create(request);
        return ResponseEntity.created(URI.create("/api/v1/investments#" + id)).body(Map.of("id", id));
    }

    @PutMapping("/investments/{id}")
    @Operation(summary = "Change name, symbol or asset class with current version and original denomination")
    public ResponseEntity<Void> edit(@PathVariable long id, @Valid @RequestBody Asset request) {
        investments.rename(id, request);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/investments/{id}/prices")
    public Price price(@PathVariable long id, @Valid @RequestBody Price request) {
        return investments.price(id, request);
    }

    @PostMapping("/investments/{id}/trades")
    @Operation(summary = "Post a buy or sale with fees in asset currency and optional asset-to-cash rate")
    public ResponseEntity<Map<String, Long>> execute(@PathVariable long id, @RequestHeader("Idempotency-Key") UUID key,
                                                      @Valid @RequestBody Trade request) {
        var trade = investments.trade(id, key, request);
        var result = Map.of("id", trade.id());
        return trade.created() ? ResponseEntity.created(URI.create("/api/v1/transactions/" + trade.id())).body(result)
                : ResponseEntity.ok(result);
    }
}
