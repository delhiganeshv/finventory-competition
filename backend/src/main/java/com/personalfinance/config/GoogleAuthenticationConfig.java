package com.personalfinance.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Profiles;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@Profile("!dev | prod")
public class GoogleAuthenticationConfig {
    static class GoogleConfigured implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            var environment = context.getEnvironment();
            // Only prod may boot without a provider. Partial credentials still fail validation.
            return !environment.acceptsProfiles(Profiles.of("prod"))
                    || StringUtils.hasText(environment.getProperty("GOOGLE_CLIENT_ID"))
                    || StringUtils.hasText(environment.getProperty("GOOGLE_CLIENT_SECRET"));
        }
    }

    @Bean
    @Conditional(GoogleConfigured.class)
    ClientRegistrationRepository googleRegistration(@Value("${GOOGLE_CLIENT_ID:}") String clientId,
                                                     @Value("${GOOGLE_CLIENT_SECRET:}") String clientSecret) {
        if (!StringUtils.hasText(clientId) || !StringUtils.hasText(clientSecret)) {
            throw new IllegalStateException("Google OAuth2 client credentials are required.");
        }
        var google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId)
                .clientSecret(clientSecret)
                .issuerUri("https://accounts.google.com")
                .scope("openid", "email", "profile")
                .build();
        return new InMemoryClientRegistrationRepository(google);
    }
}
