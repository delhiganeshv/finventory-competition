package com.personalfinance;

import com.personalfinance.enums.CategoryType;
import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.service.CategoryWriteGuard;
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

import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
@Testcontainers
class CategoryManagementTest {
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
    @Autowired CategoryWriteGuard guard;
    @Autowired JsonMapper json;

    private static final String PATH = "/api/v1/categories";

    private final String subject = UUID.randomUUID().toString();
    private final String other = UUID.randomUUID().toString();
    private long owner;

    @BeforeEach
    void provision() {
        owner = identities.provision("local", subject, "Synthetic", null).getId();
        identities.provision("local", other, "Other", null);
    }

    private ResultActions create(String name, Long parent) throws Exception {
        return mvc.perform(post(PATH).with(user(subject)).with(csrf()).contentType("application/json")
                .content("""
                        {"name":"%s","type":"EXPENSE","parentId":%s,"icon":"tag","color":"#005151"}
                        """.formatted(name, parent)));
    }

    private long id(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("id").asLong();
    }

    private ResultActions edit(long id, String name, Long parent, int version) throws Exception {
        return mvc.perform(put(PATH + "/" + id).with(user(subject)).with(csrf()).contentType("application/json")
                .content("""
                        {"name":"%s","parentId":%s,"version":%d}
                        """.formatted(name, parent, version)));
    }

    private ResultActions action(long id, String action, int version) throws Exception {
        return mvc.perform(post(PATH + "/" + id + "/" + action).with(user(subject)).with(csrf())
                .contentType("application/json").content("{\"version\":" + version + "}"));
    }

    @Test
    void concurrentProvisioningAndLaterLoginsKeepCustomizations() throws Exception {
        var login = UUID.randomUUID().toString();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> identities.provision("local", login, "New", null).getId());
            var second = pool.submit(() -> identities.provision("local", login, "New", null).getId());
            assertThat(first.get()).isEqualTo(second.get());
            assertThat(jdbc.queryForObject("select count(*) from categories where user_id=?", Long.class, first.get()))
                    .isEqualTo(16);
        }
        var salary = jdbc.queryForObject("select id from categories where user_id=? and name='Salary'", Long.class, owner);
        edit(salary, "Wages", null, 0).andExpect(status().isOk());
        action(salary, "archive", 1).andExpect(status().isOk());
        identities.provision("local", subject, "Updated", null);
        mvc.perform(get(PATH + "?type=INCOME&archived=true").with(user(subject)))
                .andExpect(jsonPath("$.items[0].name").value("Wages")).andExpect(jsonPath("$.items[0].id").value(salary));
        mvc.perform(get(PATH + "?type=INCOME").with(user(subject))).andExpect(jsonPath("$.totalElements").value(5));
        mvc.perform(get(PATH + "?type=EXPENSE&rootOnly=true&size=2&page=1").with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(10)).andExpect(jsonPath("$.items[0].name").value("Food & Dining"));
    }

    @Test
    void validatesOwnerFiltersAndRequestFields() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH).with(user(subject))).andExpect(status().isForbidden());
        for (var query : new String[]{"rootOnly=true&parentId=1", "size=101", "page=-1", "archived=yes",
                "type=OTHER", "type=INCOME&type=EXPENSE", "userId=1", "parentId=0"}) {
            mvc.perform(get(PATH + "?" + query).with(user(subject))).andExpect(status().isBadRequest());
        }
        for (var field : new String[]{"\"userId\":2", "\"archived\":true", "\"icon\":\"unknown\"", "\"color\":\"blue\""}) {
            mvc.perform(post(PATH).with(user(subject)).with(csrf()).contentType("application/json")
                    .content("{\"name\":\"New\",\"type\":\"EXPENSE\"," + field + "}")).andExpect(status().isBadRequest());
        }
        create("   ", null).andExpect(status().isBadRequest());
        create("x".repeat(81), null).andExpect(status().isBadRequest());
        long root = id(create("  Pets  ", null).andExpect(jsonPath("$.name").value("Pets")));
        mvc.perform(put(PATH + "/" + root).with(user(subject)).with(csrf()).contentType("application/json")
                .content("""
                        {"name":"Pets","version":0,"type":"INCOME"}
                        """)).andExpect(status().isBadRequest());
        mvc.perform(get(PATH + "?parentId=" + root).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(post(PATH + "/" + root + "/archive").with(user(other)).with(csrf())
                .contentType("application/json").content("{\"version\":0}")).andExpect(status().isNotFound());
        var foreign = jdbc.queryForObject("select id from categories where user_id<>? limit 1", Long.class, owner);
        create("Test", foreign).andExpect(status().isNotFound());
    }

    @Test
    void enforcesSiblingScopesAndOneLevelAcrossMovesAndArchival() throws Exception {
        long a = id(create("Pets", null));
        long b = id(create("Home", null));
        long child = id(create("Care", a));
        var income = jdbc.queryForObject("select id from categories where user_id=? and type='INCOME' limit 1",
                Long.class, owner);
        create("pets", null).andExpect(status().isConflict());
        create("CARE", a).andExpect(status().isConflict());
        create("Care", income).andExpect(status().isConflict());
        create("Nested", child).andExpect(status().isConflict());
        edit(a, "Pets", a, 0).andExpect(status().isConflict());
        edit(a, "Pets", child, 0).andExpect(status().isConflict());
        edit(a, "Pets", b, 0).andExpect(status().isConflict());
        action(a, "archive", 0).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
        mvc.perform(get(PATH + "?parentId=" + a).with(user(subject)))
                .andExpect(jsonPath("$.items[0].parentName").value("Pets"));
        action(child, "archive", 0).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        create("care", a).andExpect(status().isConflict());
        edit(a, "Pets", b, 0).andExpect(status().isConflict());
        action(a, "archive", 0).andExpect(status().isOk());
        create("New", a).andExpect(status().isConflict());
        action(child, "restore", 1).andExpect(status().isConflict());
        action(a, "restore", 0).andExpect(status().isConflict());
        action(a, "restore", 1).andExpect(status().isOk());
        action(child, "restore", 1).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(child))
                .andExpect(jsonPath("$.icon").value("tag")).andExpect(jsonPath("$.color").value("#005151"));
        edit(child, "Care", b, 2).andExpect(status().isOk()).andExpect(jsonPath("$.parentName").value("Home"));
        edit(child, "Old", null, 2).andExpect(status().isConflict());
        edit(child, "Care", null, 3).andExpect(status().isOk()).andExpect(jsonPath("$.parentId").doesNotExist());
    }

    @Test
    void concurrentCaseVariantsReserveOneNameAndOnlyOneEditWins() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> create("Local", null).andReturn().getResponse().getStatus());
            var second = pool.submit(() -> create("LOCAL", null).andReturn().getResponse().getStatus());
            assertThat(java.util.List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
            long root = id(create("Original", null));
            var edit = pool.submit(() -> edit(root, "Changed", null, 0).andReturn().getResponse().getStatus());
            var archive = pool.submit(() -> action(root, "archive", 0).andReturn().getResponse().getStatus());
            assertThat(java.util.List.of(edit.get(), archive.get())).containsExactlyInAnyOrder(200, 409);
        }
    }

    @Test
    void historyKeepsItsCategoryThroughRenamingMovingAndArchiving() throws Exception {
        long root = id(create("Pets", null));
        long child = id(create("Food", root));
        long event = jdbc.queryForObject("""
                insert into transaction_events(user_id, kind, status, amount, currency, transaction_date,
                    category_id, operation_id, request_fingerprint)
                values (?, 'EXPENSE', 'POSTED', 5, 'USD', '2026-01-10', ?, ?, 'fixture') returning id
                """, Long.class, owner, child, UUID.randomUUID());
        edit(child, "Pet food", null, 0).andExpect(status().isOk());
        action(child, "archive", 1).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("""
                select c.name from transaction_events e join categories c on c.id = e.category_id
                where e.user_id = ? and e.id = ? and c.id = ? and c.archived and c.parent_id is null
                """, String.class, owner, event, child)).isEqualTo("Pet food");
    }

    @Test
    void serializesRacingMovesAndRejectsArchivedPostingTargets() throws Exception {
        long a = id(create("Pets", null));
        long b = id(create("Home", null));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> edit(a, "Pets", b, 0).andReturn().getResponse().getStatus());
            var second = pool.submit(() -> edit(b, "Home", a, 0).andReturn().getResponse().getStatus());
            assertThat(java.util.List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
        }
        long id = id(create("Archive", null));
        action(id, "archive", 0).andExpect(status().isOk());
        var principal = User.withUsername(subject).password("unused").roles("USER").build();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        try {
            assertThatThrownBy(() -> transactions.execute(status -> guard.lockActive(id, CategoryType.EXPENSE)))
                    .isInstanceOf(BusinessConflictException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
