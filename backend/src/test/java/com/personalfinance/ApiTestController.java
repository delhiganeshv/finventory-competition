package com.personalfinance;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@TestComponent
@RestController
@RequestMapping("/api/v1/test-resources")
class ApiTestController {

    @PostMapping
    TestResource create(@Valid @RequestBody TestResource request) {
        return request;
    }

    @GetMapping
    int list(@RequestParam @Min(0) int page) {
        return page;
    }

    @GetMapping("/missing")
    void missing() {
        throw new ResourceNotFoundException();
    }

    @GetMapping("/conflict")
    void conflict() {
        throw new BusinessConflictException();
    }

    @GetMapping("/unexpected")
    void unexpected() {
        throw new IllegalStateException("private internal database information");
    }

    record TestResource(@NotBlank String displayName, @Pattern(regexp = "[0-9]+\\.[0-9]{2}") String amount,
                        LocalDate effectiveDate) {
    }
}
