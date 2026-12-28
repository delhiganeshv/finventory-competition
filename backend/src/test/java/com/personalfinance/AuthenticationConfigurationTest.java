package com.personalfinance;

import com.personalfinance.config.GoogleAuthenticationConfig;
import com.personalfinance.config.LocalAuthenticationConfig;
import com.personalfinance.config.JudgeAuthenticationConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AuthenticationConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(GoogleAuthenticationConfig.class, LocalAuthenticationConfig.class, JudgeAuthenticationConfig.class);

    @Test
    void productionStartsWithoutAnyLoginProviderWhenCredentialsAreAbsent() {
        context.withPropertyValues("spring.profiles.active=prod", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET=")
                .run(result -> {
                    assertThat(result).hasNotFailed();
                    assertThat(result).doesNotHaveBean(ClientRegistrationRepository.class);
                    assertThat(result).doesNotHaveBean(InMemoryUserDetailsManager.class);
                });
    }

    @Test
    void productionRejectsPlaintextJudgeCredentials() {
        context.withPropertyValues("spring.profiles.active=prod", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET=",
                        "FINVENTORY_JUDGE_PASSWORD_HASH=" + UUID.randomUUID())
                .run(result -> assertThat(result).hasFailed());
    }

    @Test
    void productionRejectsPartialCredentials() {
        context.withPropertyValues("spring.profiles.active=prod", "GOOGLE_CLIENT_ID=" + UUID.randomUUID(), "GOOGLE_CLIENT_SECRET=")
                .run(result -> {
                    assertThat(result).hasFailed();
                    assertThat(result.getStartupFailure()).hasRootCauseMessage("Google OAuth2 client credentials are required.");
                });
    }

    @Test
    void productionWithCredentialsHasOnlyGoogleRegistration() {
        context.withPropertyValues("GOOGLE_CLIENT_ID=" + UUID.randomUUID(),
                        "GOOGLE_CLIENT_SECRET=" + UUID.randomUUID())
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
    void developmentFailsClosedWithoutBothLocalCredentials() {
        context.withPropertyValues("spring.profiles.active=dev", "FINVENTORY_DEV_DEMO_ONE_PASSWORD=",
                        "FINVENTORY_DEV_DEMO_TWO_PASSWORD=" + UUID.randomUUID())
                .run(result -> {
                    assertThat(result).hasFailed();
                    assertThat(result.getStartupFailure())
                            .hasRootCauseMessage("Two distinct local development passwords are required.");
                });
    }

    @Test
    void developmentDoesNotRequireGoogleCredentials() {
        context.withPropertyValues("spring.profiles.active=dev", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET=",
                        "FINVENTORY_DEV_DEMO_ONE_PASSWORD=" + UUID.randomUUID(),
                        "FINVENTORY_DEV_DEMO_TWO_PASSWORD=" + UUID.randomUUID())
                .run(result -> {
                    assertThat(result).hasSingleBean(InMemoryUserDetailsManager.class);
                    assertThat(result).doesNotHaveBean(ClientRegistrationRepository.class);
                });
    }
}
