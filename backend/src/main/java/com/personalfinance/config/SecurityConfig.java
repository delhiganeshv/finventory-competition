package com.personalfinance.config;

import com.personalfinance.security.IdentityLoginSuccessHandler;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.util.Set;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, Environment environment,
                                            ObjectProvider<ClientRegistrationRepository> registrations,
                                            ObjectProvider<JudgeAuthenticationConfig> judges,
                                            @Value("${server.address:}") String address,
                                            IdentityLoginSuccessHandler successHandler,
                                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors)
            throws Exception {
        boolean dev = environment.acceptsProfiles(Profiles.of("dev & !prod"));
        if (environment.acceptsProfiles(Profiles.of("dev & prod"))) {
            throw new IllegalStateException("Development and production profiles cannot be combined.");
        }
        if (dev && !"127.0.0.1".equals(address)) {
            throw new IllegalStateException("Development authentication requires the loopback server address.");
        }

        boolean google = registrations.getIfAvailable() != null;
        boolean judge = judges.getIfAvailable() != null;
        if (judge && google) {
            throw new IllegalStateException("Configure only one production login provider.");
        }
        String login = judge ? JudgeAuthenticationConfig.LOGIN : "/api/v1/auth/dev-login";
        http.authorizeHttpRequests(auth -> {
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf", "/api/v1/auth/method").permitAll();
                    if (environment.acceptsProfiles(Profiles.of("prod"))) {
                        auth.requestMatchers(HttpMethod.GET, SpaConfig.PAGES).permitAll()
                                .requestMatchers(HttpMethod.HEAD, SpaConfig.PAGES).permitAll()
                                .requestMatchers(HttpMethod.GET, "/assets/**", "/licenses/**").permitAll()
                                .requestMatchers(HttpMethod.HEAD, "/assets/**", "/licenses/**").permitAll();
                    }
                    if (dev) {
                        auth.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs",
                                "/v3/api-docs.yaml", "/v3/api-docs/**").permitAll();
                    }
                    if (dev || judge) {
                        auth.requestMatchers(HttpMethod.POST, login).permitAll();
                    } else if (google) {
                        auth.requestMatchers(HttpMethod.GET, "/oauth2/authorization/google",
                                "/login/oauth2/code/google").permitAll();
                    }
                    auth.anyRequest().hasRole("USER");
                })
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, failure) ->
                                errors.resolveException(request, response, null, failure))
                        .accessDeniedHandler((request, response, failure) ->
                                errors.resolveException(request, response, null, failure)))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults()
                                .matcher(HttpMethod.POST, "/api/v1/auth/logout"))
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));

        if (dev || judge) {
            http.formLogin(form -> form.loginPage(login)
                    .loginProcessingUrl(login)
                    .successHandler(successHandler)
                    .failureHandler((request, response, failure) ->
                            errors.resolveException(request, response, null, failure)));
        } else if (google) {
            http.oauth2Login(oauth -> oauth
                    .loginPage("/oauth2/authorization/google")
                    .authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
                    .userInfoEndpoint(user -> user.userAuthoritiesMapper(authorities ->
                            Set.of(new SimpleGrantedAuthority("ROLE_USER"))))
                    .successHandler(successHandler)
                    .failureHandler((request, response, failure) ->
                            errors.resolveException(request, response, null, failure)));
        }
        return http.build();
    }
}
