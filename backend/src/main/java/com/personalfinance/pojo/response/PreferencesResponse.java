package com.personalfinance.pojo.response;

import com.personalfinance.model.UserPreferences;
import com.personalfinance.model.UserPreferences.Appearance;

public record PreferencesResponse(String reportingCurrency, String timezone, String language, String locale,
                                  Appearance appearance, String accent, boolean onboardingCompleted) {
    public static PreferencesResponse from(UserPreferences preferences) {
        return new PreferencesResponse(preferences.getReportingCurrency(), preferences.getTimezone(),
                preferences.getLanguage(), preferences.getLocale(), preferences.getAppearance(),
                preferences.getAccent(), preferences.isOnboardingCompleted());
    }
}
