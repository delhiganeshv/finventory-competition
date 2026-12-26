package com.personalfinance;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.service.AccountWriteGuard;
import com.personalfinance.service.UserIdentityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
@Testcontainers
class AccountManagementTest {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("GOOGLE_CLIENT_ID", () -> UUID.randomUUID().toString());
        registry.add("GOOGLE_CLIENT_SECRET", () -> UUID.randomUUID().toString());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserIdentityService identities;
    @Autowired TransactionTemplate transactions;
    @Autowired AccountWriteGuard guard;
    @Autowired JsonMapper json;

    private static final String PATH = "/api/v1/accounts";
    private static final String BODY = """
            {"name":"Travel","type":"CREDIT_CARD","currency":"USD","creditLimit":"300",
             "openingBalance":"-21.50","openingDate":"2025-01-01","icon":"card","color":"#005151"}
            """;
    private static final String EDIT = """
            {"version":0,"name":"Holiday","creditLimit":"400.75","color":"#abcdef","icon":"wallet"}
            """;
    private static final String CORRECT = """
            {"version":0,"openingBalance":"15.10","openingDate":"2025-01-02"}
            """;

    private final String subject = UUID.randomUUID().toString();
    private final String other = UUID.randomUUID().toString();
    private final UUID key = UUID.randomUUID();
    private long owner;

    @BeforeEach
    void provision() {
        owner = identities.provision("local", subject, "Synthetic", null).getId();
        identities.provision("local", other, "Other", null);
    }

    private ResultActions create(String login, UUID operation, String body) throws Exception {
        return mvc.perform(post(PATH).with(user(login)).with(csrf()).header("Idempotency-Key", operation)
                .contentType("application/json").content(body));
    }

    private long id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void createsEditsAndReplaysFromImmutableMetadata() throws Exception {
        var result = create(subject, key, BODY).andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value("-21.5")).andExpect(jsonPath("$.version").value(0));
        long id = id(result);
        mvc.perform(get(PATH + "/" + id).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.canCorrectOpening").value(true));
        result.andExpect(header().string("Location", PATH + "/" + id));
        mvc.perform(put(PATH + "/" + id).with(user(subject)).with(csrf()).contentType("application/json").content(EDIT))
                .andExpect(status().isOk()).andExpect(jsonPath("$.creditLimit").value("400.75"))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(put(PATH + "/" + id).with(user(subject)).with(csrf()).contentType("application/json").content(EDIT))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
        create(subject, key, BODY.replace("-21.50", "-21.5")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Holiday")).andExpect(jsonPath("$.id").value(id));
        create(subject, key, BODY.replace("-21.50", "21.50")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
        create(other, key, BODY).andExpect(status().isCreated());
        mvc.perform(get(PATH + "/" + id + "/transactions").with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.items[0].amount").value("21.5"))
                .andExpect(jsonPath("$.items[0].signedAmount").value("-21.5"));
    }

    @Test
    void rejectsMalformedInputsAndInaccessibleResources() throws Exception {
        mvc.perform(post(PATH).with(user(subject)).with(csrf()).contentType("application/json").content(BODY))
                .andExpect(status().isBadRequest());
        for (var invalid : List.of(BODY.replace("USD", "ZZZ"), BODY.replace("USD", "JPY"),
                BODY.replace("300", "-1"), BODY.replace("CREDIT_CARD", "BANK"), BODY.replace("Travel", "  "),
                BODY.replace("\"-21.50\"", "1.00000000000000000001"), BODY.replace("USD", "XXX"),
                BODY.replace("Travel", "a".repeat(81)), BODY.replace("card", "unknown"), BODY.replace("#005151", "red"),
                BODY.replace("2025", "2999"), BODY.replace("-21.50", "2.001"), BODY.replace("-21.50", "1e5"),
                BODY.replace("CREDIT_CARD", "UNKNOWN"), BODY.replace("{", "{\"userId\":1,"))) {
            create(subject, key, invalid).andExpect(status().isBadRequest());
        }
        mvc.perform(get(PATH + "?sort=name").with(user(subject))).andExpect(status().isBadRequest());
        mvc.perform(get(PATH + "?size=101").with(user(subject))).andExpect(status().isBadRequest());
        long id = id(create(subject, key, BODY).andExpect(status().isCreated()));
        String url = PATH + "/" + id;
        mvc.perform(get(url).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(get(url + "/transactions").with(user(other))).andExpect(status().isNotFound());
        mvc.perform(put(url).with(user(other)).with(csrf()).contentType("application/json").content(EDIT))
                .andExpect(status().isNotFound());
        mvc.perform(put(url).with(user(subject)).with(csrf()).contentType("application/json")
                .content(EDIT.replace("{", "{\"currency\":\"INR\","))).andExpect(status().isBadRequest());
        mvc.perform(post(url + "/archive").with(user(other)).with(csrf()).contentType("application/json")
                .content("{\"version\":0}")).andExpect(status().isNotFound());
    }

    @Test
    void correctsZeroOnceAndPreservesArchivedPositionsAcrossPages() throws Exception {
        String url = PATH + "/" + id(create(subject, key, BODY.replace("-21.50", "0")).andExpect(status().isCreated()));
        create(subject, UUID.randomUUID(), BODY.replace("USD", "INR").replace("-21.50", "8")).andExpect(status().isCreated());
        create(subject, UUID.randomUUID(), BODY).andExpect(status().isCreated());
        mvc.perform(put(url + "/opening-balance").with(user(subject)).with(csrf()).contentType("application/json")
                .content(CORRECT.replace("15.10", "2.001"))).andExpect(status().isBadRequest());
        mvc.perform(put(url + "/opening-balance").with(user(subject)).with(csrf()).contentType("application/json")
                .content(CORRECT)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.openingDate").value("2025-01-02")).andExpect(jsonPath("$.balance").value("15.1"));
        mvc.perform(put(url + "/opening-balance").with(user(subject)).with(csrf()).contentType("application/json")
                .content(CORRECT)).andExpect(status().isConflict());
        mvc.perform(post(url + "/archive").with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"version\":1}")).andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get(PATH + "?size=1").with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totals[0].balance").value("8")).andExpect(jsonPath("$.totals[1].balance").value("-6.4"));
        mvc.perform(get(PATH + "?archived=true").with(user(subject)))
                .andExpect(jsonPath("$.items[0].balance").value("15.1"));
        mvc.perform(get(url + "/transactions").with(user(subject))).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].date").value("2025-01-02"));
        mvc.perform(post(url + "/restore").with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"version\":2}")).andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(false));
    }

    @Test
    void retriesAfterEffectFailureAndSerializesConcurrentCreations() throws Exception {
        jdbc.execute("alter table transaction_events add constraint fail_opening check (amount <> 21.5) not valid");
        try {
            create(subject, key, BODY).andExpect(status().isInternalServerError());
            assertThat(jdbc.queryForObject("select count(*) from accounts where user_id=?", Long.class, owner)).isZero();
        } finally {
            jdbc.execute("alter table transaction_events drop constraint fail_opening");
        }
        jdbc.execute("alter table account_effects add constraint fail_insert check (signed_amount <> -21.5) not valid");
        try {
            create(subject, key, BODY).andExpect(status().isInternalServerError());
            for (var table : List.of("accounts", "transaction_events", "account_effects")) {
                assertThat(jdbc.queryForObject("select count(*) from " + table + " where user_id=?", Long.class, owner)).isZero();
            }
        } finally {
            jdbc.execute("alter table account_effects drop constraint fail_insert");
        }
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = List.of(1, 2).stream().map(i -> pool.submit(() -> {
                start.await();
                return create(subject, key, BODY).andReturn().getResponse().getStatus();
            })).toList();
            start.countDown();
            assertThat(List.of(results.getFirst().get(10, TimeUnit.SECONDS), results.getLast().get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 200);
        }
        assertThat(jdbc.queryForObject("select count(*) from account_effects where user_id=?", Long.class, owner)).isOne();
    }

    @Test
    void checksPostedPrecisionAndCreditAcrossOwners() throws Exception {
        String input = BODY.replace("USD", "BHD").replace("-21.50", "0.123");
        long id = id(create(subject, key, input).andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value("0.123")));
        create(other, key, BODY).andExpect(status().isCreated());
        mvc.perform(get(PATH).with(user(subject))).andExpect(jsonPath("$.totals.length()").value(1))
                .andExpect(jsonPath("$.totals[0].currency").value("BHD"))
                .andExpect(jsonPath("$.totals[0].balance").value("0.123"));
        mvc.perform(put(PATH + "/" + id + "/opening-balance").with(user(other)).with(csrf())
                .contentType("application/json").content(CORRECT)).andExpect(status().isNotFound());
        mvc.perform(post(PATH + "/" + id + "/archive").with(user(subject)).with(csrf())
                .contentType("application/json").content("{\"version\":9}")).andExpect(status().isConflict());
        create(subject, UUID.randomUUID(), BODY.replace("USD", "JPY").replace("-21.50", "1"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value("1"));
    }

    @Test
    void postingLockSerializesArchiveAndBlocksCorrectionAfterHistory() throws Exception {
        long id = id(create(subject, key, BODY).andExpect(status().isCreated()));
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var posting = pool.submit(() -> {
                var principal = User.withUsername(subject).password("unused").roles("USER").build();
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
                try {
                    transactions.executeWithoutResult(status -> {
                        guard.lockActive(id);
                        locked.countDown();
                        try {
                            if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("Timed out");
                        } catch (InterruptedException interrupted) {
                            throw new AssertionError(interrupted);
                        }
                        jdbc.update("""
                                with category as (insert into categories(user_id,name,type) values (?,'Test','INCOME') returning id),
                                event as (insert into transaction_events(user_id,kind,status,amount,currency,transaction_date,
                                category_id,operation_id,request_fingerprint)
                                select ?,'INCOME','POSTED',1,'USD','2025-01-01',id,?,'test' from category returning id)
                                insert into account_effects(user_id,transaction_id,account_id,signed_amount,currency)
                                select ?,id,?,1,'USD' from event
                                """, owner, owner, UUID.randomUUID(), owner, id);
                    });
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            var archive = pool.submit(() -> mvc.perform(post(PATH + "/" + id + "/archive").with(user(subject))
                    .with(csrf()).contentType("application/json").content("{\"version\":0}")));
            try {
                assertThatThrownBy(() -> archive.get(200, TimeUnit.MILLISECONDS))
                        .isInstanceOf(java.util.concurrent.TimeoutException.class);
            } finally {
                release.countDown();
            }
            posting.get();
            archive.get().andExpect(status().isOk()).andExpect(jsonPath("$.balance").value("-20.5"));
        }
        mvc.perform(put(PATH + "/" + id + "/opening-balance").with(user(subject)).with(csrf())
                .contentType("application/json").content(CORRECT.replace("\"version\":0", "\"version\":1")))
                .andExpect(status().isConflict());
        mvc.perform(get(PATH + "/" + id + "/transactions?size=1").with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.items[0].kind").value("INCOME"));
        mvc.perform(get(PATH + "/" + id).with(user(subject))).andExpect(status().isOk());
        var context = SecurityContextHolder.getContext();
        var principal = User.withUsername(subject).password("unused").roles("USER").build();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        try {
            assertThatThrownBy(() -> transactions.execute(status -> guard.lockActive(id)))
                    .isInstanceOf(BusinessConflictException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
