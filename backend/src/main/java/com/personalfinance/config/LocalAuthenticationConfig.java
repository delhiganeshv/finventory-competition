package com.personalfinance.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@Profile("dev & !prod")
public class LocalAuthenticationConfig {
    @Bean
    InMemoryUserDetailsManager localUsers(
            @Value("${FINVENTORY_DEV_DEMO_ONE_PASSWORD:}") String firstPassword,
            @Value("${FINVENTORY_DEV_DEMO_TWO_PASSWORD:}") String secondPassword) {
        if (!StringUtils.hasText(firstPassword) || !StringUtils.hasText(secondPassword)
                || firstPassword.equals(secondPassword)) {
            throw new IllegalStateException("Two distinct local development passwords are required.");
        }
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(
                User.withUsername("demo-one").password(encoder.encode(firstPassword)).roles("USER").build(),
                User.withUsername("demo-two").password(encoder.encode(secondPassword)).roles("USER").build());
    }
}
