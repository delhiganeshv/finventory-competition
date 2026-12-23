package com.personalfinance;

import com.personalfinance.config.GoogleAuthenticationConfig;
import com.personalfinance.config.LocalAuthenticationConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

import static org.assertj.core.api.Assertions.assertThat;

class AuthenticationConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(GoogleAuthenticationConfig.class, LocalAuthenticationConfig.class);

    @Test
    void productionFailsClosedWithoutCredentials() {
        context.withPropertyValues("spring.profiles.active=prod", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET=")
                .run(result -> {
                    assertThat(result).hasFailed();
                    assertThat(result.getStartupFailure()).hasRootCauseMessage("Google OAuth2 client credentials are required.");
                });
    }

    @Test
    void productionWithCredentialsHasOnlyGoogleRegistration() {
        context.withPropertyValues("GOOGLE_CLIENT_ID=synthetic-client", "GOOGLE_CLIENT_SECRET=synthetic-value")
                .run(result -> {
                    assertThat(result).hasSingleBean(ClientRegistrationRepository.class);
                    assertThat(result).doesNotHaveBean(InMemoryUserDetailsManager.class);
                    var registration = result.getBean(ClientRegistrationRepository.class)
                            .findByRegistrationId("google");
                    assertThat(registration.getScopes()).containsExactlyInAnyOrder("openid", "email", "profile");
                    assertThat(registration.getProviderDetails().getIssuerUri()).isEqualTo("https://accounts.google.com");
                });
    }

    @Test
    void developmentDoesNotRequireGoogleCredentials() {
        context.withPropertyValues("spring.profiles.active=dev", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET=")
                .run(result -> {
                    assertThat(result).hasSingleBean(InMemoryUserDetailsManager.class);
                    assertThat(result).doesNotHaveBean(ClientRegistrationRepository.class);
                });
    }
}
