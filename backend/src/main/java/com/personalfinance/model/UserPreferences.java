package com.personalfinance.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "user_preferences")
public class UserPreferences {
    public enum Appearance { LIGHT, DARK, SYSTEM }

    @Id
    private Long userId;

    @Column(nullable = false, length = 3)
    private String reportingCurrency;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(nullable = false, length = 2)
    private String language;

    @Column(nullable = false, length = 5)
    private String locale;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 6)
    private Appearance appearance;

    @Column(nullable = false, length = 7)
    private String accent;

    @Column(nullable = false)
    private boolean onboardingCompleted;

    protected UserPreferences() {
    }

    public void update(String reportingCurrency, String timezone, Appearance appearance, String accent) {
        this.reportingCurrency = reportingCurrency;
        this.timezone = timezone;
        this.appearance = appearance;
        this.accent = accent;
    }

    public void completeOnboarding() {
        onboardingCompleted = true;
    }

    public String getReportingCurrency() { return reportingCurrency; }
    public String getTimezone() { return timezone; }
    public String getLanguage() { return language; }
    public String getLocale() { return locale; }
    public Appearance getAppearance() { return appearance; }
    public String getAccent() { return accent; }
    public boolean isOnboardingCompleted() { return onboardingCompleted; }
}
