package com.personalfinance.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

@Configuration(proxyBeanMethods = false)
@Profile("dev & !prod")
public class LocalAuthenticationConfig {
    @Bean
    InMemoryUserDetailsManager localUsers() {
        return new InMemoryUserDetailsManager(syntheticUser("demo-one"), syntheticUser("demo-two"));
    }

    private UserDetails syntheticUser(String name) {
        // Public synthetic credentials, for the explicitly loopback-bound development server only.
        return User.withUsername(name).password("{noop}" + name).roles("USER").build();
    }
}
