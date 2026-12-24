package com.personalfinance.controller;

import com.personalfinance.pojo.request.PreferencesRequest;
import com.personalfinance.pojo.response.PreferencesResponse;
import com.personalfinance.service.UserPreferencesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
@ApiResponse(responseCode = "200", description = "Current preferences", content = @Content(
        mediaType = "application/json", schema = @Schema(implementation = PreferencesResponse.class)))
@ApiResponse(responseCode = "401", description = "Sign-in required")
@ApiResponse(responseCode = "403", description = "Access denied or invalid CSRF token")
public class UserPreferencesController {
    private final UserPreferencesService preferences;

    public UserPreferencesController(UserPreferencesService preferences) {
        this.preferences = preferences;
    }

    @GetMapping("/preferences")
    @Operation(summary = "Get preferences for the signed-in user")
    public PreferencesResponse current() {
        return preferences.current();
    }

    @PutMapping("/preferences")
    @Operation(summary = "Replace display preferences while preserving onboarding status")
    @ApiResponse(responseCode = "400", description = "Invalid preferences")
    public PreferencesResponse update(@Valid @RequestBody PreferencesRequest request) {
        return preferences.update(request);
    }

    @PostMapping("/onboarding/complete")
    @Operation(summary = "Save initial preferences and complete onboarding in one transaction")
    @ApiResponse(responseCode = "400", description = "Invalid preferences")
    @ApiResponse(responseCode = "409", description = "Onboarding already completed")
    public PreferencesResponse complete(@Valid @RequestBody PreferencesRequest request) {
        return preferences.complete(request);
    }
}
