package com.personalfinance.controller;

import com.personalfinance.pojo.response.CsrfResponse;
import com.personalfinance.pojo.response.AuthenticationMethodResponse;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {
    private final Environment environment;

    public AuthController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/api/v1/auth/method")
    public AuthenticationMethodResponse method() {
        return new AuthenticationMethodResponse(environment.acceptsProfiles(Profiles.of("dev & !prod")) ? "local" : "google");
    }

    @GetMapping("/api/v1/auth/csrf")
    public CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getHeaderName(), token.getToken());
    }
}
