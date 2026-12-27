package com.personalfinance;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.CookieManager;
import java.net.URI;
import java.util.UUID;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import com.jayway.jsonpath.JsonPath;
import org.springframework.test.web.servlet.MvcResult;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("dev")
@Import(ApiTestController.class)
class OpenApiDevelopmentTest {

    private static final String FIRST_PASSWORD = UUID.randomUUID().toString();
    private static final String SECOND_PASSWORD = UUID.randomUUID().toString();

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void applicationProperties(DynamicPropertyRegistry registry) {
        registry.add("FINVENTORY_DEV_DEMO_ONE_PASSWORD", () -> FIRST_PASSWORD);
        registry.add("FINVENTORY_DEV_DEMO_TWO_PASSWORD", () -> SECOND_PASSWORD);
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private MockMvc mvc;

    @LocalServerPort
    private int port;

    @Test
    void realLocalHttpSessionUsesHttpOnlyLaxCookieAndRotatesOnLogin() throws Exception {
        var base = URI.create("http://127.0.0.1:" + port);
        var cookies = new CookieManager();
        try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            var csrf = client.send(HttpRequest.newBuilder(base.resolve("/api/v1/auth/csrf")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(csrf.statusCode()).isEqualTo(200);
            assertThat(csrf.headers().firstValue("Set-Cookie").orElseThrow())
                    .contains("HttpOnly", "SameSite=Lax").doesNotContain("Secure");
            String before = cookies.getCookieStore().getCookies().getFirst().getValue();
            String token = JsonPath.read(csrf.body(), "$.token");
            var login = client.send(HttpRequest.newBuilder(base.resolve("/api/v1/auth/dev-login"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .header("X-CSRF-TOKEN", token)
                            .POST(HttpRequest.BodyPublishers.ofString("username=demo-one&password=" + FIRST_PASSWORD)).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(login.statusCode()).isEqualTo(204);
            assertThat(cookies.getCookieStore().getCookies().getFirst().getValue()).isNotEqualTo(before);
            var me = client.send(HttpRequest.newBuilder(base.resolve("/api/v1/users/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(me.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(me.body(), "$.displayName")).isEqualTo("Demo One");
        }
    }

    @Test
    void generatesJsonAndYamlFromCode() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Finventory API"))
                .andExpect(jsonPath("$.paths['/api/v1/budgets'].get.parameters.length()").value(3))
                .andExpect(jsonPath("$.paths['/api/v1/budgets'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/goals/{id}/entries'].post.parameters[?(@.name == 'Idempotency-Key')]").isNotEmpty())
                .andExpect(jsonPath("$.components.schemas.GoalEntryRequest.properties.amount.type").value("string"))
                .andExpect(jsonPath("$.paths['/api/v1/reports'].get.parameters.length()").value(4))
                .andExpect(jsonPath("$.paths['/api/v1/reports'].get.responses['200'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ReportResponse"))
                .andExpect(jsonPath("$.paths['/api/v1/dashboard'].get.parameters.length()").value(4))
                .andExpect(jsonPath("$.paths['/api/v1/dashboard'].get.responses['200'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/DashboardResponse"))
                .andExpect(jsonPath("$.paths['/api/v1/users/me/preferences'].get.responses['200'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/PreferencesResponse"))
                .andExpect(jsonPath("$.paths['/api/v1/accounts'].post.responses['201'].headers.Location").exists())
                .andExpect(jsonPath("$.paths['/api/v1/accounts'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/accounts'].post.parameters[0].name").value("Idempotency-Key"))
                .andExpect(jsonPath("$.paths['/api/v1/accounts'].get.parameters.length()").value(3))
                .andExpect(jsonPath("$.components.schemas.AccountResponse.properties.balance.type").value("string"))
                .andExpect(jsonPath("$.paths['/api/v1/transactions'].post.responses['201'].headers.Location").exists())
                .andExpect(jsonPath("$.paths['/api/v1/transactions'].post.parameters[0].name").value("Idempotency-Key"))
                .andExpect(jsonPath("$.components.schemas.TransactionResponse.properties.signedAmount.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.TransactionResponse.properties.destinationSignedAmount.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.CreateTransactionRequest.properties.destinationAccountId.type").value("integer"))
                .andExpect(jsonPath("$.components.schemas.TransactionResponse.properties.date.format").value("date"))
                .andExpect(jsonPath("$.components.schemas.TransactionResponse.properties.expectedDate.format").value("date"))
                .andExpect(jsonPath("$.components.schemas.TransactionResponse.properties.overdue.type").value("boolean"))
                .andExpect(jsonPath("$.paths['/api/v1/transactions/{id}'].put.requestBody").exists())
                .andExpect(jsonPath("$.paths['/api/v1/transactions/{id}/post'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/transactions/{id}/mark-pending'].post.requestBody").exists())
                .andExpect(jsonPath("$.paths['/api/v1/transactions/{id}/cancel'].post.requestBody").exists())
                .andExpect(jsonPath("$.paths['/api/v1/transactions/{id}/void'].post.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/transactions/{id}/refunds'].post.responses['201']").exists())
                .andExpect(jsonPath("$.components.schemas.ApiProblem.properties.code.type").value("string"))
                .andExpect(jsonPath("$.paths['/api/v1/transactions'].post.responses['409'].content['application/problem+json'].schema['$ref']")
                        .value("#/components/schemas/ApiProblem"))
                .andExpect(jsonPath("$.paths['/api/v1/accounts/{id}/transactions'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me/preferences'].put").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me/onboarding/complete'].post.responses['409']").exists())
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.paths['/api/v1/test-resources'].post").exists())
                .andExpect(jsonPath("$.components.schemas.TestResource.properties.amount.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.TestResource.properties.effectiveDate.format").value("date"));
        mvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Finventory API")))
                .andExpect(content().string(containsString("/api/v1/test-resources")));
    }

    @Test
    void localLoginUsesFixedIdentitiesAndCsrfProtectedSessions() throws Exception {
        mvc.perform(get("/api/v1/auth/method"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.method").value("local"));
        MvcResult initial = mvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) initial.getRequest().getSession(false);
        String initialId = session.getId();
        String token = JsonPath.read(initial.getResponse().getContentAsString(), "$.token");

        mvc.perform(post("/api/v1/auth/dev-login").session(session)
                        .param("username", "demo-one").param("password", FIRST_PASSWORD))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mvc.perform(post("/api/v1/auth/dev-login").session(session).header("X-CSRF-TOKEN", "invalid")
                        .param("username", "demo-one").param("password", FIRST_PASSWORD))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/dev-login").session(session).header("X-CSRF-TOKEN", token)
                        .param("username", "arbitrary").param("password", FIRST_PASSWORD))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/dev-login").session(session).header("X-CSRF-TOKEN", token)
                        .param("username", "demo-one").param("password", SECOND_PASSWORD))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/dev-login").session(session).header("X-CSRF-TOKEN", token)
                        .with(request -> {
                            request.setRequestedSessionId(initialId);
                            request.setRequestedSessionIdValid(true);
                            return request;
                        })
                        .param("username", "demo-one").param("password", FIRST_PASSWORD))
                .andExpect(status().isNoContent());
        assertThat(session.getId()).isNotEqualTo(initialId);
        Number firstId = JsonPath.read(mvc.perform(get("/api/v1/users/me").session(session)
                        .header("X-User-Id", "123456").param("userId", "123456"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Demo One"))
                .andReturn().getResponse().getContentAsString(), "$.id");

        MockHttpSession second = login("demo-two", SECOND_PASSWORD);
        Number secondId = JsonPath.read(mvc.perform(get("/api/v1/users/me").session(second))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Demo Two"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        assertThat(secondId).isNotEqualTo(firstId);
        mvc.perform(get("/api/v1/users/me").session(login("demo-one", FIRST_PASSWORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(firstId));

        mvc.perform(post("/api/v1/auth/logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN", token))
                .andExpect(status().isForbidden());
        String fresh = csrfToken(session);
        mvc.perform(post("/api/v1/auth/logout").session(session).header("X-CSRF-TOKEN", fresh))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(get("/api/v1/users/me").session(second)).andExpect(status().isOk());
    }

    @Test
    void retainsSettingsAcrossLocalSessionsAndSeparatesIdentities() throws Exception {
        String path = "/api/v1/users/me/preferences";
        var first = login("demo-one", FIRST_PASSWORD);
        var other = login("demo-two", SECOND_PASSWORD);
        String input = """
                {"reportingCurrency":"GBP","timezone":"Europe/London","appearance":"LIGHT","accent":"#245CB0"}
                """;
        mvc.perform(put(path)
                        .session(first).header("X-CSRF-TOKEN", csrfToken(first))
                        .contentType("application/json").content(input))
                .andExpect(status().isOk()).andExpect(jsonPath("$.onboardingCompleted").value(false));
        mvc.perform(post("/api/v1/auth/logout").session(first).header("X-CSRF-TOKEN", csrfToken(first)))
                .andExpect(status().isNoContent());
        mvc.perform(get(path).session(login("demo-one", FIRST_PASSWORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reportingCurrency").value("GBP"))
                .andExpect(jsonPath("$.timezone").value("Europe/London"))
                .andExpect(jsonPath("$.appearance").value("LIGHT"))
                .andExpect(jsonPath("$.accent").value("#245CB0"));
        mvc.perform(get(path).session(other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reportingCurrency").value("INR"));
    }

    private MockHttpSession login(String name, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = csrfToken(session);
        mvc.perform(post("/api/v1/auth/dev-login").session(session).header("X-CSRF-TOKEN", token)
                        .param("username", name).param("password", password))
                .andExpect(status().isNoContent());
        return session;
    }

    private String csrfToken(MockHttpSession session) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/v1/auth/csrf").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");
    }

    @Test
    void servesSwaggerUiAndConfiguration() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk());
    }
}
