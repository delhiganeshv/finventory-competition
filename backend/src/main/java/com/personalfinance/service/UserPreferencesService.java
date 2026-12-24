package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.UserPreferences;
import com.personalfinance.pojo.request.PreferencesRequest;
import com.personalfinance.pojo.response.PreferencesResponse;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class UserPreferencesService {
    private final UserPreferencesRepository preferences;
    private final AuthenticatedUser owner;

    public UserPreferencesService(UserPreferencesRepository preferences, AuthenticatedUser owner) {
        this.preferences = preferences;
        this.owner = owner;
    }

    @Transactional(readOnly = true)
    public PreferencesResponse current() {
        return preferences.findById(owner.id()).map(PreferencesResponse::from)
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public PreferencesResponse update(PreferencesRequest request) {
        var current = forUpdate();
        apply(current, request);
        return PreferencesResponse.from(current);
    }

    @Transactional
    public PreferencesResponse complete(PreferencesRequest request) {
        var current = forUpdate();
        if (current.isOnboardingCompleted()) {
            throw new BusinessConflictException();
        }
        apply(current, request);
        current.completeOnboarding();
        return PreferencesResponse.from(current);
    }

    private UserPreferences forUpdate() {
        return preferences.findByUserId(owner.id()).orElseThrow(ResourceNotFoundException::new);
    }

    private void apply(UserPreferences current, PreferencesRequest request) {
        current.update(request.reportingCurrency(), request.timezone(),
                UserPreferences.Appearance.valueOf(request.appearance()),
                request.accent().toUpperCase(Locale.ROOT));
    }
}
