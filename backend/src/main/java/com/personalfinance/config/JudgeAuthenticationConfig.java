package com.personalfinance.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

@Configuration(proxyBeanMethods = false)
@Profile("prod & !dev")
@ConditionalOnProperty(name = "FINVENTORY_JUDGE_PASSWORD_HASH")
public class JudgeAuthenticationConfig {
    public static final String LOGIN = "/api/v1/auth/judge-login";

    @Bean
    InMemoryUserDetailsManager judgeUsers(@Value("${FINVENTORY_JUDGE_PASSWORD_HASH}") String hash) {
        if (!hash.matches("[$]2[aby][$]1[0-2][$][./A-Za-z0-9]{53}")) {
            throw new IllegalStateException("Judge access requires a bcrypt hash with cost 10 to 12.");
        }
        var judge = User.withUsername("judge").password("{bcrypt}" + hash).roles("USER", "JUDGE").build();
        return new InMemoryUserDetailsManager(judge);
    }
}
