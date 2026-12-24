package com.personalfinance;

import com.personalfinance.security.IdentityLoginSuccessHandler;
import com.personalfinance.service.UserIdentityService;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class PersonalFinanceApplicationTest {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void applicationProperties(DynamicPropertyRegistry registry) {
        registry.add("GOOGLE_CLIENT_ID", () -> UUID.randomUUID().toString());
        registry.add("GOOGLE_CLIENT_SECRET", () -> UUID.randomUUID().toString());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserIdentityService identities;

    private static final String PREFERENCES = "/api/v1/users/me/preferences";
    private static final String COMPLETE = "/api/v1/users/me/onboarding/complete";
    private static final String INITIAL = """
            {"reportingCurrency":"USD","timezone":"America/New_York","appearance":"DARK","accent":"#aabbcc"}
            """;

    @Test
    void scopesPreferencesToTheSessionAndCompletesOnlyOnce() throws Exception {
        identities.provision("local", "first", "First", null);
        identities.provision("local", "second", "Second", null);
        mvc.perform(get(PREFERENCES)).andExpect(status().isUnauthorized());
        mvc.perform(get(PREFERENCES).with(user("first")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportingCurrency").value("INR"))
                .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"))
                .andExpect(jsonPath("$.language").value("en"))
                .andExpect(jsonPath("$.locale").value("en-IN"))
                .andExpect(jsonPath("$.appearance").value("SYSTEM"))
                .andExpect(jsonPath("$.accent").value("#005151"))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
        mvc.perform(post(COMPLETE).with(user("first")).contentType("application/json").content(INITIAL))
                .andExpect(status().isForbidden());
        mvc.perform(post(COMPLETE).with(user("first")).with(csrf()).contentType("application/json").content(INITIAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accent").value("#AABBCC"))
                .andExpect(jsonPath("$.onboardingCompleted").value(true));
        mvc.perform(put(PREFERENCES).with(user("first")).with(csrf()).contentType("application/json")
                        .content(INITIAL.replace("USD", "EUR")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.onboardingCompleted").value(true));
        mvc.perform(post(COMPLETE).with(user("first")).with(csrf()).contentType("application/json").content(INITIAL))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
        identities.provision("local", "first", "Renamed", null);
        mvc.perform(get(PREFERENCES).with(user("first")))
                .andExpect(jsonPath("$.reportingCurrency").value("EUR"))
                .andExpect(jsonPath("$.timezone").value("America/New_York"))
                .andExpect(jsonPath("$.appearance").value("DARK"))
                .andExpect(jsonPath("$.onboardingCompleted").value(true));
        mvc.perform(get(PREFERENCES).with(user("second")))
                .andExpect(jsonPath("$.reportingCurrency").value("INR"))
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
    }

    @Test
    void rejectsInvalidPreferencesAndClientOwnershipWithoutPartialWrites() throws Exception {
        identities.provision("local", "invalid", "Invalid", null);
        for (String body : List.of(INITIAL.replace("USD", "ZZZ"), INITIAL.replace("America/New_York", "+05:30"),
                INITIAL.replace("DARK", "AUTO"), INITIAL.replace("\"DARK\"", "1"), INITIAL.replace("#aabbcc", "red"),
                INITIAL.replace("{", "{\"userId\":1,"), INITIAL.replace("{", "{\"onboardingCompleted\":true,"))) {
            mvc.perform(post(COMPLETE).with(user("invalid")).with(csrf()).contentType("application/json").content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        }
        mvc.perform(get(PREFERENCES).with(user("invalid")))
                .andExpect(jsonPath("$.reportingCurrency").value("INR"))
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
    }

    @Autowired
    private Flyway flyway;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private IdentityLoginSuccessHandler loginSuccess;

    @LocalServerPort
    private int port;

    @Autowired
    private ServerProperties serverProperties;

    @Test
    void productionSessionCookieIsSecureHttpOnlyAndLax() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/csrf"))
                            .GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("Set-Cookie").orElseThrow())
                    .contains("Secure", "HttpOnly", "SameSite=Lax");
            assertThat(serverProperties.getServlet().getSession().getTimeout()).isEqualTo(Duration.ofMinutes(30));
        }
    }

    @Test
    void documentationAndTestEndpointsAreUnavailableByDefault() throws Exception {
        for (String path : new String[]{"/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config",
                "/swagger-ui.html", "/swagger-ui/index.html", "/webjars/swagger-ui/5.35.1/index.html",
                "/webjars/swagger-ui/index.html", "/api/v1/test-resources"}) {
            mvc.perform(get(path).with(user("test").roles("USER"))).andExpect(status().isNotFound());
        }
    }

    @Test
    void unauthenticatedApiUsesProblemDetailsAndDevelopmentLoginIsUnavailable() throws Exception {
        mvc.perform(get("/api/v1/auth/method"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.method").value("google"));
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.instance").value("/api/v1/users/me"))
                .andExpect(header().doesNotExist("Location"));
        mvc.perform(post("/api/v1/auth/dev-login").with(csrf())
                        .param("username", "demo-one").param("password", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me").with(user("no-role").roles("OTHER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("https://accounts.google.com/")));
    }

    @Test
    void provisionsMockedOidcIdentityAndRetainsIdWhenEmailChanges() throws Exception {
        var first = mockIdentity("initial@example.invalid");
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        loginSuccess.onAuthenticationSuccess(request, response, first);
        assertThat(response.getRedirectedUrl()).isEqualTo("/");
        Long id = jdbcTemplate.queryForObject("SELECT id FROM users WHERE provider_subject = 'mock-subject'", Long.class);

        loginSuccess.onAuthenticationSuccess(request, new MockHttpServletResponse(),
                mockIdentity("changed@example.invalid"));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE provider_subject = 'mock-subject'", Long.class))
                .isEqualTo(1L);
        mvc.perform(get("/api/v1/users/me").with(oidcLogin().oidcUser((OidcUser) first.getPrincipal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.displayName").value("Synthetic Google"))
                .andExpect(jsonPath("$.email").value("changed@example.invalid"))
                .andExpect(jsonPath("$.providerSubject").doesNotExist());
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO users (identity_provider, provider_subject, display_name)
                VALUES ('google', 'mock-subject', 'Duplicate')
                """)).isInstanceOf(DuplicateKeyException.class);
    }

    private OAuth2AuthenticationToken mockIdentity(String email) {
        var token = OidcIdToken.withTokenValue("synthetic-token")
                .subject("mock-subject").claim("name", "Synthetic Google")
                .claim("email", email).claim("email_verified", true).build();
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
        var principal = new DefaultOidcUser(authorities, token);
        return new OAuth2AuthenticationToken(principal, authorities, "google");
    }

    @Test
    void backfillsIdentitiesThatPredatePreferences() throws Exception {
        // Exercise the upgrade independently from the application's already migrated schema.
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("upgrade_test").target("1").load().migrate();
        jdbcTemplate.update("""
                INSERT INTO upgrade_test.users (identity_provider, provider_subject, display_name)
                VALUES ('google', 'prior-owner', 'Existing')
                """);
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("upgrade_test").load().migrate();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM upgrade_test.users u JOIN upgrade_test.user_preferences p ON u.id = p.user_id
                WHERE p.reporting_currency = 'INR' AND NOT p.onboarding_completed
                """, Long.class)).isEqualTo(1L);
    }

    @Test
    void connectsToPostgresAndInitializesFlyway() {
        assertThat(jdbcTemplate.queryForObject("SELECT current_database()", String.class))
                .isEqualTo(postgres.getDatabaseName());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL", Boolean.class))
                .isTrue();
        assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
    }
}
