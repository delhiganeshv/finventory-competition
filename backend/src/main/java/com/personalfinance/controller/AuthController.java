package com.personalfinance.controller;

import com.personalfinance.config.JudgeAuthenticationConfig;
import com.personalfinance.pojo.response.CsrfResponse;
import com.personalfinance.pojo.response.AuthenticationMethodResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {
    private final String method;

    public AuthController(Environment environment, ObjectProvider<ClientRegistrationRepository> registrations,
                          ObjectProvider<JudgeAuthenticationConfig> judges) {
        if (environment.acceptsProfiles(Profiles.of("dev & !prod"))) {
            method = "local";
        } else if (judges.getIfAvailable() != null) {
            method = "judge";
        } else {
            method = registrations.getIfAvailable() == null ? "unavailable" : "google";
        }
    }

    @GetMapping("/api/v1/auth/method")
    public AuthenticationMethodResponse method() {
        return new AuthenticationMethodResponse(method);
    }

    @GetMapping("/api/v1/auth/csrf")
    public CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getHeaderName(), token.getToken());
    }
}
