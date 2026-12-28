package com.personalfinance;

import com.personalfinance.service.UserIdentityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS, properties = "automation.delay=3600000")
@AutoConfigureMockMvc
@Testcontainers
class TransactionManagementTest {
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
    @Autowired com.personalfinance.service.RecurringService rules;
    @Autowired com.personalfinance.service.AutomationJob automation;
    @Autowired JsonMapper json;

    private static final String PATH = "/api/v1/transactions";
    private final String subject = UUID.randomUUID().toString();
    private final String other = UUID.randomUUID().toString();
    private final UUID key = UUID.randomUUID();
    private long owner;
    private long account;
    private long expense;
    private long income;

    @BeforeEach
    void provision() throws Exception {
        owner = identities.provision("local", subject, "Synthetic", null).getId();
        identities.provision("local", other, "Other", null);
        account = id(mvc.perform(post("/api/v1/accounts").with(user(subject)).with(csrf())
                .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json").content("""
                        {"name":"Travel","type":"CREDIT_CARD","currency":"USD","openingBalance":"-21.50",
                         "openingDate":"2025-01-01"}
                        """)).andExpect(status().isCreated()));
        expense = category("EXPENSE", owner);
        income = category("INCOME", owner);
    }

    private void verifyBackup() throws Exception {
        var bytes = mvc.perform(get(DATA + "backup.json").with(user(subject))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        var target = UUID.randomUUID().toString();
        identities.provision("local", target, "Restore", null);
        var result = mvc.perform(post(DATA + "restore/preview").with(user(target)).with(csrf())
                .contentType("application/json").content(bytes)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var token = json.readTree(result).get("token").asString();
        mvc.perform(post(DATA + "restore?confirmed=true&token=" + token).with(user(target)).with(csrf())
                .contentType("application/json").content(bytes)).andExpect(status().isOk());
        var restored = mvc.perform(get(DATA + "backup.json").with(user(target))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        var data = json.readTree(bytes).get("data");
        var copy = json.readTree(restored).get("data");
        for (var name : data.propertyNames()) {
            assertThat(copy.get(name).size()).as(name).isEqualTo(data.get(name).size());
        }
    }

    private static final String DATA = "/api/v1/data/";

    @Test
    void rollsBackFirstCsvPostingAndReceiptWhenSecondWriteFails() throws Exception {
        var template = mvc.perform(get(DATA + "template.csv").with(user(subject))).andReturn().getResponse().getContentAsString();
        var category = jdbc.queryForObject("select name from categories where id=?", String.class, income);
        var csv = template + "2025-01-02,INCOME,Travel," + category + ",3,USD,One,\r\n"
                + "2025-01-03,INCOME,Travel," + category + ",9.77,USD,Two,\r\n";
        var result = mvc.perform(post(DATA + "preview").with(user(subject)).with(csrf())
                .contentType("text/csv").content(csv)).andExpect(status().isOk()).andReturn().getResponse();
        var token = json.readTree(result.getContentAsByteArray()).get("token").asString();
        var url = DATA + "import?token=" + token + "&selected=2,3";
        mvc.perform(post(url).with(user(other)).with(csrf()).contentType("text/csv").content(csv))
                .andExpect(status().isConflict());
        jdbc.execute("alter table account_effects add constraint fail_csv check (signed_amount <> 9.77) not valid");
        try {
            mvc.perform(post(url).with(user(subject)).with(csrf()).contentType("text/csv").content(csv))
                    .andExpect(status().is5xxServerError());
            assertThat(jdbc.queryForObject("select count(*) from transaction_events where user_id=?", Long.class, owner))
                    .isOne();
            assertThat(jdbc.queryForObject("select count(*) from csv_imports where user_id=?", Long.class, owner)).isZero();
        } finally {
            jdbc.execute("alter table account_effects drop constraint fail_csv");
        }
        mvc.perform(post(url).with(user(subject)).with(csrf()).contentType("text/csv").content(csv))
                .andExpect(status().isOk()).andExpect(content().string("2"));
        mvc.perform(post(DATA + "preview").with(user(subject)).with(csrf())
                .contentType("text/csv").content(new byte[524289])).andExpect(status().isBadRequest());
    }

    @Test
    void validatesAndConfirmsSelectedCsvOnlyOnce() throws Exception {
        var header = mvc.perform(get(DATA + "template.csv").with(user(subject)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var categoryName = jdbc.queryForObject("select name from categories where id=?", String.class, expense);
        var row = "2025-01-02,EXPENSE,Travel," + categoryName + ",1.25,USD,\"=SUM(1,2)\",\"first\nsecond\"\r\n";
        var file = header + row + row + row.replace("1.25,", "1.256,") + row.replace("Travel", "Missing")
                + row.replace("USD", "EUR") + row.replace(categoryName, "Unknown");
        var preview = mvc.perform(post(DATA + "preview").with(user(subject)).with(csrf()).contentType("text/csv").content(file))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].duplicate").value(false))
                .andExpect(jsonPath("$.rows[1].duplicate").value(true))
                .andExpect(jsonPath("$.rows[2].error").isString()).andExpect(jsonPath("$.rows[3].error").isString())
                .andExpect(jsonPath("$.rows[4].error").isString()).andExpect(jsonPath("$.rows[5].error").isString())
                .andReturn().getResponse().getContentAsString();
        var token = json.readTree(preview).get("token").asString();
        var url = DATA + "import?token=" + token + "&selected=2,3";
        mvc.perform(post(url).with(user(subject)).with(csrf()).contentType("text/csv").content(file))
                .andExpect(status().isConflict());
        mvc.perform(post(url + "&duplicates=3").with(user(subject)).with(csrf()).contentType("text/csv").content(file))
                .andExpect(status().isOk()).andExpect(content().string("2"));
        mvc.perform(post(url + "&duplicates=3").with(user(subject)).with(csrf()).contentType("text/csv").content(file))
                .andExpect(status().isConflict());
        var history = mvc.perform(get(DATA + "transactions.csv?type=EXPENSE").with(user(subject)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(history).contains("\"'=SUM(1,2)\"", "first\nsecond").doesNotContain("OPENING_BALANCE");
        mvc.perform(get(DATA + "transactions.csv").with(user(other))).andExpect(content().string(
                org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SUM"))));
        mvc.perform(get(DATA + "reports.csv?period=CUSTOM&from=2025-01-01&to=2025-01-31&currency=USD")
                .with(user(subject))).andExpect(status().isOk()).andExpect(content().string(
                org.hamcrest.Matchers.containsString("2.5")));
        for (var malformed : List.of("bad,headers", header + "\"unfinished")) {
            mvc.perform(post(DATA + "preview").with(user(subject)).with(csrf()).contentType("text/csv")
                    .content(malformed)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void restoresOnlyAnEmptyOwnerAndRollsBackInconsistentEffects() throws Exception {
        var file = mvc.perform(get(DATA + "backup.json").with(user(subject))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(file).doesNotContain(subject, "provider_subject", "user_id", "password", "fingerprint", "email");
        var inspect = DATA + "restore/preview";
        mvc.perform(post(inspect).with(user(subject)).with(csrf()).contentType("application/json").content(file))
                .andExpect(status().isConflict());
        var result = mvc.perform(post(inspect).with(user(other)).with(csrf()).contentType("application/json").content(file))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var token = json.readTree(result).get("token").asString();
        var restore = DATA + "restore?confirmed=true&token=" + token;
        mvc.perform(post(restore).with(user(other)).with(csrf()).contentType("application/json").content(file + " "))
                .andExpect(status().isBadRequest());
        var invalidLink = (tools.jackson.databind.node.ObjectNode) json.readTree(file);
        var effect = (tools.jackson.databind.node.ObjectNode) invalidLink.get("data").get("account_effects").get(0);
        effect.put("account_id", "999999999999");
        mvc.perform(post(inspect).with(user(other)).with(csrf()).contentType("application/json")
                .content(json.writeValueAsBytes(invalidLink))).andExpect(status().isBadRequest());
        for (var broken : List.of("{}", file.replace("\"version\":1", "\"version\":2"),
                file.replace("-21.5000", "-31.5000"), file.replace("\"format\":", "\"user_id\":1,\"format\":"))) {
            assertThat(broken).isNotEqualTo(file);
            mvc.perform(post(inspect).with(user(other)).with(csrf()).contentType("application/json").content(broken))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/accounts").with(user(other))).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(post(restore).with(user(other)).with(csrf()).contentType("application/json").content(file))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/accounts").with(user(other))).andExpect(jsonPath("$.items[0].name").value("Travel"))
                .andExpect(jsonPath("$.items[0].id").value(org.hamcrest.Matchers.not((int) account)));
        mvc.perform(post(restore).with(user(other)).with(csrf()).contentType("application/json").content(file))
                .andExpect(status().isConflict());
    }

    @Test
    void reconcilesPostedPositionsAndOrdinaryFlowIndependently() throws Exception {
        long bank = openInr("Bank", "BANK", "10000.00");
        long cash = openInr("Cash", "CASH", "2000.00");
        long card = openInr("Card", "CREDIT_CARD", "-3000.00");
        postInr(bank, "Salary", "INCOME", "30000.00");
        postInr(bank, "Groceries", "EXPENSE", "1500.00");
        postInr(cash, "Food & Dining", "EXPENSE", "500.00");
        postInr(card, "Shopping", "EXPENSE", "2000.00");

        mvc.perform(get("/api/v1/accounts").with(user(subject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[1].balance").value("38500"))
                .andExpect(jsonPath("$.items[2].balance").value("1500"))
                .andExpect(jsonPath("$.items[3].balance").value("-5000"))
                .andExpect(jsonPath("$.totals[0].currency").value("INR"))
                .andExpect(jsonPath("$.totals[0].balance").value("35000"))
                .andExpect(jsonPath("$.totals[1].currency").value("USD"))
                .andExpect(jsonPath("$.totals[1].balance").value("-21.5"));

        // Check every event, including those without an effect, before comparing signed amounts.
        assertThat(jdbc.queryForObject("""
                select count(*) from transaction_events t
                where t.user_id=? and t.currency='INR'
                and (select count(*) from account_effects e where e.transaction_id=t.id) <> 1
                """, Long.class, owner)).isZero();
        var amounts = jdbc.queryForList("""
                select e.signed_amount from transaction_events t
                join account_effects e on e.transaction_id=t.id
                where t.user_id=? and t.currency='INR' and t.status='POSTED' order by t.id
                """, BigDecimal.class, owner);
        assertThat(amounts).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("10000"), new BigDecimal("2000"), new BigDecimal("-3000"),
                        new BigDecimal("30000"), new BigDecimal("-1500"), new BigDecimal("-500"), new BigDecimal("-2000"));
        var net = jdbc.queryForObject("""
                select sum(e.signed_amount) from transaction_events t
                join account_effects e on e.transaction_id=t.id
                where t.user_id=? and t.currency='INR' and t.status='POSTED' and t.kind in ('INCOME','EXPENSE')
                """, BigDecimal.class, owner);
        assertThat(net).isEqualByComparingTo("26000");
    }

    private static final String DASHBOARD = "/api/v1/dashboard";
    private static final String BUDGETS = "/api/v1/budgets";
    private static final String GOALS = "/api/v1/goals";

    private ResultActions createPlan(String path, String body, UUID operation) throws Exception {
        return mvc.perform(post(path).with(user(subject)).with(csrf()).header("Idempotency-Key", operation)
                .contentType("application/json").content(body));
    }

    private ResultActions budgets(String month) throws Exception {
        return mvc.perform(get(BUDGETS).param("month", month).with(user(subject))).andExpect(status().isOk());
    }

    @Test
    void monthlyBudgetsTrackPostingEditsVoidsAndRefundDatesWithoutChangingPositions() throws Exception {
        long bank = openInr("Bank", "BANK", "1000");
        String overall = "{\"month\":\"2025-01\",\"amount\":\"10.01\"}";
        String scoped = overall.replace("{", "{\"categoryId\":" + expense + ",");
        long limit = id(createPlan(BUDGETS, overall, key).andExpect(status().isCreated()));
        mvc.perform(get(BUDGETS + "/" + limit).with(user(subject))).andExpect(status().isOk());
        mvc.perform(get(BUDGETS + "/" + limit).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(get(BUDGETS).param("month", "2025-13").with(user(subject))).andExpect(status().isBadRequest());
        createPlan(BUDGETS, overall, UUID.randomUUID()).andExpect(status().isConflict());
        createPlan(BUDGETS, scoped, UUID.randomUUID()).andExpect(status().isCreated());
        mvc.perform(get(BUDGETS).param("month", "2025-01").param("size", "1").with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.items[0].id").value(limit));
        mvc.perform(get(BUDGETS).param("month", "2025-01").param("page", "1").param("size", "1").with(user(subject)))
                .andExpect(jsonPath("$.items[0].categoryId").value(expense));
        createPlan(BUDGETS, scoped, UUID.randomUUID()).andExpect(status().isConflict());
        createPlan(BUDGETS, scoped.replace("2025-01", "2025-02"), UUID.randomUUID()).andExpect(status().isCreated());
        createPlan(BUDGETS, scoped.replace(":" + expense + ",", ":" + income + ","), key).andExpect(status().isConflict());
        for (String amount : List.of("0", "-1", "1.001", "1e3")) {
            createPlan(BUDGETS, overall.replace("10.01", amount), key).andExpect(status().isBadRequest());
        }
        mvc.perform(post(BUDGETS).with(user(other)).with(csrf()).contentType("application/json").content(scoped))
                .andExpect(status().isNotFound());
        mvc.perform(delete(BUDGETS + "/" + limit + "?version=0").with(user(other)).with(csrf()))
                .andExpect(status().isNotFound());
        long pending = id(postEntry(key, outstanding(inrDraft(bank, expense, "12.51"), "PENDING"))
                .andExpect(status().isCreated()));
        postEntry(UUID.randomUUID(), inrDraft(bank, income, "100")).andExpect(status().isCreated());
        postEntry(UUID.randomUUID(), body(expense, "100")).andExpect(status().isCreated());
        budgets("2025-01").andExpect(jsonPath("$.items[0].utilized").value("0"));
        action(pending, "post", 0).andExpect(status().isOk());
        budgets("2025-01").andExpect(jsonPath("$.items[0].remaining").value("-2.5"))
                .andExpect(jsonPath("$.items[1].overspent").value("2.5")).andExpect(jsonPath("$.items[1].percentage").value("124.98"));
        long posted = id(postEntry(UUID.randomUUID(), inrDraft(bank, expense, "5")).andExpect(status().isCreated()));
        edit(posted, 0, inrDraft(bank, expense, "3")).andExpect(status().isOk());
        budgets("2025-01").andExpect(jsonPath("$.items[0].utilized").value("15.51"));
        report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.netExpenses").value("15.51"))
                .andExpect(jsonPath("$.budgets[0].utilized").value("15.51"));
        action(posted, "void", 1).andExpect(status().isOk());
        refund(pending, 1, "2.01", UUID.randomUUID()).andExpect(status().isCreated());
        budgets("2025-02").andExpect(jsonPath("$.items[0].utilized").value("-2.01"));
        budgets("2025-01").andExpect(jsonPath("$.items[0].utilized").value("12.51"));
        long different = jdbc.queryForObject("select max(id) from categories where user_id=? and type='EXPENSE'",
                Long.class, owner);
        postEntry(UUID.randomUUID(), inrDraft(bank, different, "1.01")).andExpect(status().isCreated());
        budgets("2025-01").andExpect(jsonPath("$.items[0].utilized").value("13.52"))
                .andExpect(jsonPath("$.items[1].utilized").value("12.51"));
        mvc.perform(get(BUDGETS + "/" + limit).with(user(subject))).andExpect(jsonPath("$.utilized").value("13.52"));
        mvc.perform(put(BUDGETS + "/" + limit).with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"month\":\"2025-01\",\"amount\":\"20\",\"version\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value("6.48"));
        mvc.perform(delete(BUDGETS + "/" + limit + "?version=1").with(user(subject)).with(csrf()))
                .andExpect(status().isNoContent());
        budgets("2025-01").andExpect(jsonPath("$.items.length()").value(1));
        position(bank, "1088.49", "1088.49");
        january().andExpect(jsonPath("$.netExpenses").value("13.52"));
        report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.netExpenses").value("13.52"))
                .andExpect(jsonPath("$.categories[0].percentage").value("92.53"));
        verifyBackup();
    }

    @Test
    void virtualSavingsPreserveHistoryAcrossTargetChangesWithdrawalsAndArchive() throws Exception {
        String draft = "{\"name\":\"Trip\",\"amount\":\"10\",\"targetDate\":\"2027-10-01\"}";
        long id = id(createPlan(GOALS, draft, key).andExpect(status().isCreated()));
        mvc.perform(get(GOALS + "/" + id).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(get(GOALS + "/" + id).with(user(subject))).andExpect(jsonPath("$.saved").value("0"));
        createPlan(GOALS, draft.replace("Trip", "Changed"), key).andExpect(status().isConflict());
        createPlan(GOALS, draft, key).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        String path = GOALS + "/" + id;
        String history = path + "/entries";
        String deposit = "{\"kind\":\"CONTRIBUTION\",\"amount\":\"12.25\",\"date\":\"2025-01-01\",\"version\":0}";
        mvc.perform(post(history).with(user(other)).with(csrf()).header("Idempotency-Key", key)
                .contentType("application/json").content(deposit)).andExpect(status().isNotFound());
        mvc.perform(get(history).with(user(other))).andExpect(status().isNotFound());
        for (String value : List.of("0", "0.001", "-5")) {
            createPlan(history, deposit.replace("12.25", value), key).andExpect(status().isBadRequest());
        }
        createPlan(history, deposit.replace("2025-01-01", "9999-12-31"), key).andExpect(status().isBadRequest());
        createPlan(history, deposit, key).andExpect(status().isCreated());
        createPlan(history, deposit, key).andExpect(status().isOk());
        mvc.perform(get(GOALS).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].percentage").value("122.5"))
                .andExpect(jsonPath("$.items[0].completed").value(true)).andExpect(jsonPath("$.items[0].remaining").value("0"));
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"version\":1,\"name\":\"Holiday\",\"amount\":\"15\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.remaining").value("2.75"));
        String withdrawal = "{\"kind\":\"WITHDRAWAL\",\"amount\":\"10\",\"date\":\"2025-01-02\",\"version\":2}";
        createPlan(history, withdrawal.replace("\"10\"", "\"12.26\""), UUID.randomUUID()).andExpect(status().isConflict());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(2);
            Callable<Integer> withdraw = () -> {
                gate.countDown();
                assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                return createPlan(history, withdrawal, UUID.randomUUID()).andReturn().getResponse().getStatus();
            };
            var results = pool.invokeAll(List.of(withdraw, withdraw));
            assertThat(List.of(results.getFirst().get(), results.getLast().get())).containsExactlyInAnyOrder(201, 409);
        }
        createPlan(path + "/archive", "{\"version\":3}", key).andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value("2.25"));
        createPlan(history, deposit.replace(":0}", ":4}"), UUID.randomUUID()).andExpect(status().isConflict());
        mvc.perform(get(history).with(user(subject))).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].kind").value("WITHDRAWAL"));
        mvc.perform(get(GOALS + "?archived=true").with(user(subject))).andExpect(jsonPath("$.items[0].name").value("Holiday"));
        position(account, "-21.5", "-21.5");
        mvc.perform(get(REPORTS + "?currency=USD&period=CUSTOM&from=2025-01-01&to=2025-01-31").with(user(subject)))
                .andExpect(jsonPath("$.netCashFlow").value("0")).andExpect(jsonPath("$.categories").isEmpty());
        january().andExpect(jsonPath("$.netExpenses").value("0")).andExpect(jsonPath("$.income").value("0"));
        assertThat(jdbc.queryForObject("select count(*) from transaction_events where user_id=?", Long.class, owner)).isOne();
        verifyBackup();
    }

    private static final String REPORTS = "/api/v1/reports";

    private ResultActions report(String from, String to) throws Exception {
        return mvc.perform(get(REPORTS).with(user(subject)).param("period", "CUSTOM")
                .param("from", from).param("to", to)).andExpect(status().isOk());
    }

    @Test
    void reportsUseInclusiveDatesAndIndependentFullMonthLimitsAcrossArchivedHistory() throws Exception {
        long bank = openInr("Report bank", "BANK", "1000");
        String plan = "{\"month\":\"2025-01\",\"amount\":\"10\"}";
        createPlan(BUDGETS, plan, key).andExpect(status().isCreated());
        createPlan(BUDGETS, plan.replace("{", "{\"categoryId\":" + expense + ","), UUID.randomUUID())
                .andExpect(status().isCreated());
        long purchase = id(postEntry(UUID.randomUUID(), inrDraft(bank, expense, "12.51")).andExpect(status().isCreated()));
        postEntry(UUID.randomUUID(), inrDraft(bank, income, "30").replace("2025-01-01", "2025-01-31"))
                .andExpect(status().isCreated());
        refund(purchase, 0, "2.01", UUID.randomUUID()).andExpect(status().isCreated());
        long second = jdbc.queryForObject("select max(id) from categories where user_id=? and type='EXPENSE'",
                Long.class, owner);
        postEntry(UUID.randomUUID(), inrDraft(bank, second, "1").replace("2025-01-01", "2025-02-28"))
                .andExpect(status().isCreated());
        postEntry(UUID.randomUUID(), inrDraft(bank, second, "2.01").replace("2025-01-01", "2025-02-02"))
                .andExpect(status().isCreated());
        report("2025-02-01", "2025-02-02").andExpect(jsonPath("$.netExpenses").value("0"))
                .andExpect(jsonPath("$.categories.length()").value(2))
                .andExpect(jsonPath("$.categories[0].percentage").doesNotExist())
                .andExpect(jsonPath("$.categories[1].percentage").doesNotExist());
        jdbc.update("update accounts set archived=true where id=?", bank);
        jdbc.update("update categories set archived=true where id=?", expense);

        report("2025-01-31", "2025-02-28").andExpect(jsonPath("$.income").value("30"))
                .andExpect(jsonPath("$.netExpenses").value("1")).andExpect(jsonPath("$.netCashFlow").value("29"))
                .andExpect(jsonPath("$.categories[0].percentage").value("301"))
                .andExpect(jsonPath("$.categories[1].percentage").value("-201"))
                .andExpect(jsonPath("$.categories[1].id").value(expense))
                .andExpect(jsonPath("$.budgets.length()").value(2))
                .andExpect(jsonPath("$.budgets[0].utilized").value("12.51"))
                .andExpect(jsonPath("$.budgets[1].overspent").value("2.51"))
                .andExpect(jsonPath("$.budgets[1].percentage").value("125.1"));
        report("2025-02-01", "2025-02-01").andExpect(jsonPath("$.netExpenses").value("-2.01"))
                .andExpect(jsonPath("$.categories[0].percentage").doesNotExist());
        report("2024-12-31", "2025-04-01").andExpect(jsonPath("$.series.length()").value(5))
                .andExpect(jsonPath("$.series[0].start").value("2024-12-01"))
                .andExpect(jsonPath("$.series[1].netExpenses").value("12.51"))
                .andExpect(jsonPath("$.series[2].netExpenses").value("1"))
                .andExpect(jsonPath("$.series[3].netExpenses").value("0"))
                .andExpect(jsonPath("$.series[4].start").value("2025-04-01"))
                .andExpect(jsonPath("$.netExpenses").value("13.51")).andExpect(jsonPath("$.netCashFlow").value("16.49"));
        mvc.perform(get(REPORTS).with(user(other)).param("period", "CUSTOM")
                .param("from", "2025-01-01").param("to", "2025-02-28")).andExpect(status().isOk())
                .andExpect(jsonPath("$.netExpenses").value("0")).andExpect(jsonPath("$.budgets").isEmpty())
                .andExpect(jsonPath("$.categories").isEmpty()).andExpect(jsonPath("$.currencies.length()").value(1));
        verifyBackup();
    }

    @Test
    void reportsValidateFiltersAndReturnEmptyMonthlyAndAnnualSeries() throws Exception {
        mvc.perform(get(REPORTS)).andExpect(status().isUnauthorized());
        mvc.perform(get(REPORTS).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.series.length()").value(1)).andExpect(jsonPath("$.netCashFlow").value("0"));
        mvc.perform(get(REPORTS).with(user(subject)).param("period", "CURRENT_YEAR").param("currency", "USD"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.series.length()").value(12))
                .andExpect(jsonPath("$.series[11].netExpenses").value("0"));
        for (var query : List.of("period=CUSTOM", "period=CUSTOM&from=2025-02-01&to=2025-01-31",
                "period=CUSTOM&from=2025-02-29&to=2025-03-01", "from=2025-01-01", "currency=EUR",
                "currency=USD&currency=INR", "userId=1", "period=UNKNOWN")) {
            mvc.perform(get(REPORTS + "?" + query).with(user(subject))).andExpect(status().isBadRequest());
        }
    }

    private ResultActions dashboard(String from, String to) throws Exception {
        return mvc.perform(get(DASHBOARD).with(user(subject)).param("period", "CUSTOM")
                .param("from", from).param("to", to).param("currency", "INR")).andExpect(status().isOk());
    }

    private ResultActions january() throws Exception {
        return dashboard("2025-01-01", "2025-01-31");
    }

    private String inrDraft(long bank, long category, String amount) {
        return body(category, amount).replace("\"accountId\":" + account, "\"accountId\":" + bank);
    }

    @Test
    void dashboardReconcilesEachMutationWithSignedPositions() throws Exception {
        long bank = openInr("Bank", "BANK", "20000");
        long cash = openInr("Cash", "CASH", "2000");
        long card = openInr("Card", "CREDIT_CARD", "-4000");
        createPlan(BUDGETS, "{\"month\":\"2025-01\",\"amount\":\"1000\"}", UUID.randomUUID())
                .andExpect(status().isCreated());
        january().andExpect(jsonPath("$.netWorth").value("18000"))
                .andExpect(jsonPath("$.income").value("0")).andExpect(jsonPath("$.grossExpenses").value("0"))
                .andExpect(jsonPath("$.recent").isEmpty());

        long salary = id(postEntry(key, inrDraft(bank, income, "10000")).andExpect(status().isCreated()));
        position(bank, "30000", "30000");
        long purchase = id(postEntry(UUID.randomUUID(), inrDraft(bank, expense, "3000")).andExpect(status().isCreated()));
        position(bank, "27000", "27000");
        postEntry(UUID.randomUUID(), movement("TRANSFER", bank, cash, "2000")).andExpect(status().isCreated());
        position(bank, "25000", "25000");
        position(cash, "4000", "4000");
        january().andExpect(jsonPath("$.netWorth").value("25000"));
        postEntry(UUID.randomUUID(), inrDraft(card, expense, "1000")).andExpect(status().isCreated());
        position(card, "-5000", "-5000");
        postEntry(UUID.randomUUID(), movement("CREDIT_CARD_REPAYMENT", bank, card, "2000")).andExpect(status().isCreated());
        position(bank, "23000", "23000");
        position(card, "-3000", "-3000");
        budgets("2025-01").andExpect(jsonPath("$.items[0].percentage").value("400"));
        january().andExpect(jsonPath("$.netWorth").value("24000"));
        long reversal = id(refund(purchase, 0, "500", UUID.randomUUID()).andExpect(status().isCreated()));
        position(bank, "23500", "23500");
        dashboard("2025-01-01", "2025-02-01")
                .andExpect(jsonPath("$.assets").value("27500")).andExpect(jsonPath("$.liabilities").value("3000"))
                .andExpect(jsonPath("$.netWorth").value("24500")).andExpect(jsonPath("$.income").value("10000"))
                .andExpect(jsonPath("$.grossExpenses").value("4000")).andExpect(jsonPath("$.refunds").value("500"))
                .andExpect(jsonPath("$.netExpenses").value("3500")).andExpect(jsonPath("$.netIncome").value("6500"))
                .andExpect(jsonPath("$.categories[0].netExpenses").value("3500"))
                .andExpect(jsonPath("$.recent.length()").value(5)).andExpect(jsonPath("$.recent[0].id").value(reversal));
        january().andExpect(jsonPath("$.netExpenses").value("4000"));
        report("2025-01-01", "2025-02-01").andExpect(jsonPath("$.income").value("10000"))
                .andExpect(jsonPath("$.netExpenses").value("3500")).andExpect(jsonPath("$.netCashFlow").value("6500"))
                .andExpect(jsonPath("$.budgets[0].utilized").value("4000"));
        dashboard("2025-01-01", "2025-12-31")
                .andExpect(jsonPath("$.grouping").value("month"))
                .andExpect(jsonPath("$.series.length()").value(2))
                .andExpect(jsonPath("$.series[0].start").value("2025-01-01"))
                .andExpect(jsonPath("$.series[0].income").value("10000"))
                .andExpect(jsonPath("$.series[1].netExpenses").value("-500"));
        dashboard("2025-02-01", "2025-02-01").andExpect(jsonPath("$.netExpenses").value("-500"))
                .andExpect(jsonPath("$.netIncome").value("500")).andExpect(jsonPath("$.income").value("0"))
                .andExpect(jsonPath("$.series[0].netExpenses").value("-500"))
                .andExpect(jsonPath("$.categories[0].netExpenses").value("-500"));

        String plan = outstanding(inrDraft(bank, expense, "1500"), "UPCOMING")
                .replace("{", "{\"expectedDate\":\"2025-03-01\",");
        long upcoming = id(postEntry(UUID.randomUUID(), plan).andExpect(status().isCreated()));
        position(bank, "23500", "22000");
        january().andExpect(jsonPath("$.netWorth").value("24500")).andExpect(jsonPath("$.income").value("10000"))
                .andExpect(jsonPath("$.netExpenses").value("4000")).andExpect(jsonPath("$.accounts[0].projectedBalance").value("22000"))
                .andExpect(jsonPath("$.outstanding[0].id").value(upcoming));
        report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.netExpenses").value("4000"));
        action(upcoming, "cancel", 0).andExpect(status().isOk());
        budgets("2025-01").andExpect(jsonPath("$.items[0].utilized").value("4000"));
        position(bank, "23500", "23500");
        january().andExpect(jsonPath("$.accounts[0].projectedBalance").value("23500"))
                .andExpect(jsonPath("$.outstanding").isEmpty());
        long pending = id(postEntry(UUID.randomUUID(), outstanding(inrDraft(bank, expense, "100"), "PENDING"))
                .andExpect(status().isCreated()));
        january().andExpect(jsonPath("$.accounts[0].projectedBalance").value("23400"))
                .andExpect(jsonPath("$.outstanding.length()").value(1));
        report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.netExpenses").value("4000"));
        action(pending, "post", 0).andExpect(status().isOk());
        action(pending, "post", 0).andExpect(status().isConflict());
        report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.netExpenses").value("4100"));
        january().andExpect(jsonPath("$.outstanding").isEmpty()).andExpect(jsonPath("$.netWorth").value("24400"))
                .andExpect(jsonPath("$.netExpenses").value("4100"));
        edit(salary, 0, inrDraft(cash, income, "10500")).andExpect(status().isOk());
        edit(salary, 0, inrDraft(bank, income, "1")).andExpect(status().isConflict());
        position(bank, "13400", "13400");
        position(cash, "14500", "14500");
        january().andExpect(jsonPath("$.income").value("10500")).andExpect(jsonPath("$.netWorth").value("24900"));
        report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.income").value("10500"));
        action(salary, "void", 1).andExpect(status().isOk());
        action(reversal, "void", 0).andExpect(status().isOk());
        mvc.perform(get(PATH + "/" + purchase).with(user(subject))).andExpect(jsonPath("$.refundableAmount").value("3000"));
        refund(purchase, 3, "3000", UUID.randomUUID()).andExpect(status().isConflict());
        refund(purchase, 2, "3000", UUID.randomUUID()).andExpect(status().isCreated());
        jdbc.update("update accounts set archived=true where id=?", cash);
        january().andExpect(jsonPath("$.income").value("0")).andExpect(jsonPath("$.netWorth").value("16900"))
                .andExpect(jsonPath("$.accounts[2].archived").value(true));
        dashboard("2025-02-01", "2025-02-28").andExpect(jsonPath("$.netExpenses").value("-3000"));
        report("2025-01-01", "2025-02-28").andExpect(jsonPath("$.income").value("0"))
                .andExpect(jsonPath("$.netExpenses").value("1100")).andExpect(jsonPath("$.netCashFlow").value("-1100"));
        mvc.perform(get(DASHBOARD).with(user(subject)).param("currency", "USD"))
                .andExpect(jsonPath("$.netWorth").value("-21.5")).andExpect(jsonPath("$.recent").isEmpty());
        mvc.perform(get(DASHBOARD).with(user(other))).andExpect(status().isOk())
                .andExpect(jsonPath("$.netWorth").value("0")).andExpect(jsonPath("$.series").isEmpty())
                .andExpect(jsonPath("$.accounts").isEmpty()).andExpect(jsonPath("$.recent").isEmpty())
                .andExpect(jsonPath("$.outstanding").isEmpty()).andExpect(jsonPath("$.currencies.length()").value(1));
    }

    @Test
    void validatesDashboardAndCountsOverpaymentAsCredit() throws Exception {
        mvc.perform(get(DASHBOARD)).andExpect(status().isUnauthorized());
        for (String query : List.of("currency=EUR", "period=OTHER", "period=CUSTOM", "from=2025-01-01",
                "period=CUSTOM&from=2025-02-01&to=2025-01-01", "period=CURRENT_YEAR&period=CUSTOM", "userId=2")) {
            mvc.perform(get(DASHBOARD + "?" + query).with(user(subject))).andExpect(status().isBadRequest());
        }
        long bank = openInr("Bank", "BANK", "10000");
        long card = openInr("Card", "CREDIT_CARD", "-1000");
        postEntry(key, movement("CREDIT_CARD_REPAYMENT", bank, card, "1500")).andExpect(status().isCreated());
        january().andExpect(jsonPath("$.assets").value("9000")).andExpect(jsonPath("$.liabilities").value("0"))
                .andExpect(jsonPath("$.netWorth").value("9000")).andExpect(jsonPath("$.series").isEmpty());
    }

    private static final String RULES = "/api/v1/recurring";
    private static final String INBOX = "/api/v1/notifications";

    @Test
    void ruleCreationRetriesAndFutureOccurrencesAreOwnerScoped() throws Exception {
        var start = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(5);
        var bank = openInr("Salary", "BANK", "0");
        var payload = rule(bank, income, "INCOME", "WEEKLY", start, start.plusWeeks(1), true);
        var operation = UUID.randomUUID();
        var id = id(createPlan(RULES, payload, operation).andExpect(status().isCreated()));
        createPlan(RULES, payload, operation).andExpect(jsonPath("$.id").value(id));
        createPlan(RULES, payload.replace("Rent", "Changed"), operation).andExpect(status().isConflict());
        automation.run();
        mvc.perform(get(RULES).with(user(subject))).andExpect(jsonPath("$.rules.length()").value(1))
                .andExpect(jsonPath("$.rules[0].nextDate").value(start.toString()))
                .andExpect(jsonPath("$.payments.length()").value(0));
        mvc.perform(post(RULES + "/" + id + "/state").with(user(other)).with(csrf())
                .contentType("application/json").content("""
                        {"version":0,"state":"PAUSED"}
                        """)).andExpect(status().isNotFound());
        state(id, 0, "COMPLETED").andExpect(status().isOk());
        state(id, 1, "ACTIVE").andExpect(status().isConflict());
        position(bank, "0", "0");
    }

    private String rule(long bank, long category, String type, String frequency, LocalDate start,
                        LocalDate end, boolean automatic) {
        return """
                {"transaction":{"type":"%s","title":"Rent","accountId":%d,"categoryId":%d,
                  "amount":"10","expectedDate":"%s"},"frequency":"%s","automatic":%s,"endDate":"%s"}
                """.formatted(type, bank, category, start, frequency, automatic, end);
    }

    private long schedule(String payload) throws Exception {
        return id(createPlan(RULES, payload, UUID.randomUUID()).andExpect(status().isCreated()));
    }

    private ResultActions state(long id, int version, String state) throws Exception {
        return mvc.perform(post(RULES + "/" + id + "/state").with(user(subject)).with(csrf())
                .contentType("application/json").content("""
                        {"version":%d,"state":"%s"}
                        """.formatted(version, state)));
    }

    private long generated(long rule) {
        return jdbc.queryForObject("select id from transaction_events where user_id=? and rule_id=?",
                Long.class, owner, rule);
    }

    private ResultActions refreshInbox() throws Exception {
        mvc.perform(post(INBOX + "/refresh").with(user(subject)).with(csrf())).andExpect(status().isNoContent());
        return mvc.perform(get(INBOX).with(user(subject))).andExpect(status().isOk());
    }

    @Test
    void anchoredBacklogResumesAtomicallyAndNeverChangesHistory() throws Exception {
        var bank = openInr("Monthly", "BANK", "120");
        var payload = rule(bank, expense, "EXPENSE", "MONTHLY", LocalDate.of(2025, 1, 31),
                LocalDate.of(2025, 3, 31), false);
        var id = schedule(payload.replace(",\"automatic\":false", ""));
        state(id, 0, "PAUSED").andExpect(status().isOk());
        automation.run();
        position(bank, "120", "120");
        state(id, 0, "ACTIVE").andExpect(status().isConflict());
        state(id, 1, "ACTIVE").andExpect(status().isOk());
        assertThat(rules.generateNext()).isTrue();
        var first = generated(id);
        var edited = payload.replace("Rent", "Updated").replace("{\"transaction\"", "{\"version\":3,\"transaction\"");
        mvc.perform(put(RULES + "/" + id).with(user(subject)).with(csrf()).contentType("application/json")
                .content(edited)).andExpect(status().isOk()).andExpect(jsonPath("$.nextDate").value("2025-02-28"));
        automation.run();
        automation.run();
        position(bank, "120", "90");
        mvc.perform(get(RULES + "/" + id + "/history").with(user(subject)))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].date").value("2025-03-31"))
                .andExpect(jsonPath("$[1].title").value("Updated"))
                .andExpect(jsonPath("$[2].title").value("Rent"));
        mvc.perform(get(RULES).with(user(subject))).andExpect(jsonPath("$.rules[0].state").value("COMPLETED"))
                .andExpect(jsonPath("$.payments.length()").value(3));
        mvc.perform(get(PATH + "/" + first).with(user(subject))).andExpect(jsonPath("$.overdue").value(false))
                .andExpect(jsonPath("$.scheduledDate").value("2025-01-31"))
                .andExpect(jsonPath("$.ruleId").value(id)).andExpect(jsonPath("$.status").value("PENDING"));
        action(first, "cancel", 0).andExpect(status().isOk());
        automation.run();
        position(bank, "120", "100");
        mvc.perform(get(RULES + "/" + id + "/history").with(user(other))).andExpect(status().isNotFound());
        mvc.perform(get(RULES).with(user(other))).andExpect(jsonPath("$.payments.length()").value(0));
        mvc.perform(post(RULES).with(user(other)).with(csrf()).header("Idempotency-Key", UUID.randomUUID()).contentType("application/json").content(payload))
                .andExpect(status().isNotFound());
        verifyBackup();
    }

    @Test
    void boundedDailyIncomeCatchUpAdvancesThePersistedCursorOnlyAtCommit() throws Exception {
        long bank = openInr("Daily earnings", "BANK", "0");
        var first = LocalDate.of(2025, 1, 1);
        var id = schedule(rule(bank, income, "INCOME", "DAILY", first, first.plusDays(50), true));
        automation.run();
        position(bank, "500", "500");
        mvc.perform(get(RULES).with(user(subject)))
                .andExpect(jsonPath("$.rules[0].nextDate").value(first.plusDays(50).toString()))
                .andExpect(jsonPath("$.rules[0].accountName").value("Daily earnings"));
        automation.run();
        automation.run();
        position(bank, "510", "510");
        assertThat(jdbc.queryForObject("select count(distinct scheduled_date) from transaction_events where rule_id=?",
                Long.class, id)).isEqualTo(51);
    }

    @Test
    void inaccessibleSelectionDefersOneRuleWithoutSkippingItsDateOrStarvingOtherRules() throws Exception {
        long bank = openInr("Blocked", "BANK", "50");
        long active = openInr("Available", "BANK", "0");
        var first = LocalDate.of(2025, 1, 1);
        var id = schedule(rule(bank, expense, "EXPENSE", "DAILY", first, first, true));
        schedule(rule(active, income, "INCOME", "DAILY", first, first, true));
        jdbc.update("update accounts set archived=true where id=?", bank);
        automation.run();
        assertThat(jdbc.queryForObject("select count(*) from transaction_events where rule_id=?", Long.class, id)).isZero();
        mvc.perform(get(RULES).with(user(subject)))
                .andExpect(jsonPath("$.rules[0].problem").isNotEmpty())
                .andExpect(jsonPath("$.rules[0].nextDate").value(first.toString()));
        position(active, "10", "10");
        jdbc.update("update accounts set archived=false where id=?", bank);
        state(id, 0, "PAUSED").andExpect(status().isOk());
        state(id, 1, "ACTIVE").andExpect(status().isOk());
        automation.run();
        position(bank, "40", "40");
    }

    @Test
    void automaticPostingSerializesAndLeavesShortfallForManualReview() throws Exception {
        var bank = openInr("Daily", "BANK", "15");
        var start = LocalDate.of(2025, 1, 1);
        var id = schedule(rule(bank, expense, "EXPENSE", "DAILY", start, start.plusDays(1), true));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(automation::run);
            var b = pool.submit(automation::run);
            a.get(20, TimeUnit.SECONDS);
            b.get(20, TimeUnit.SECONDS);
        }
        position(bank, "5", "-5");
        mvc.perform(get(RULES + "/" + id + "/history").with(user(subject)))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].issue").isNotEmpty())
                .andExpect(jsonPath("$[1].status").value("POSTED"));
        var pending = jdbc.queryForObject("select id from transaction_events where rule_id=? and status='PENDING'", Long.class, id);
        action(pending, "post", 0).andExpect(status().isOk());
        action(pending, "post", 0).andExpect(status().isConflict());
        automation.run();
        position(bank, "-5", "-5");
    }

    @Test
    void missingTransferQuoteDoesNotInventCredit() throws Exception {
        var usd = dollars();
        var bank = openInr("Receiver", "BANK", "0");
        var id = schedule("""
                {"transaction":{"type":"TRANSFER","title":"Move","accountId":%d,"destinationAccountId":%d,
                 "amount":"10","expectedDate":"2025-01-03"},"frequency":"YEARLY","automatic":true,"endDate":"2025-01-03"}
                """.formatted(usd, bank));
        automation.run();
        var event = generated(id);
        position(usd, "100", "90");
        position(bank, "0", "0");
        action(event, "post", 0).andExpect(status().isConflict());
        quote("82").andExpect(status().isOk());
        action(event, "post", 0).andExpect(status().isOk());
        position(bank, "820", "820");
        position(usd, "90", "90");
    }

    @Test
    void remindersAreOwnerScopedInformationalAndDeduplicated() throws Exception {
        var bank = openInr("Funding", "BANK", "50");
        var today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        var rule = schedule(rule(bank, income, "INCOME", "WEEKLY", today, today, false));
        createPlan(GOALS, """
                {"name":"Trip","amount":"10","targetDate":"%s"}
                """.formatted(today.plusDays(1)), UUID.randomUUID()).andExpect(status().isCreated());
        createPlan(DEBTS, debt(bank, "BORROWED", "50"), UUID.randomUUID()).andExpect(status().isCreated());
        createPlan(BUDGETS, """
                {"month":"%s","amount":"10"}
                """.formatted(today.toString().substring(0, 7)), UUID.randomUUID()).andExpect(status().isCreated());
        postEntry(UUID.randomUUID(), body(expense, "8").replace("2025-01-01", today.toString())
                .replace("\"accountId\":" + account, "\"accountId\":" + bank)).andExpect(status().isCreated());
        mvc.perform(put(INBOX + "/settings").with(user(subject)).with(csrf()).contentType("application/json")
                .content("""
                        {"leadDays":0,"budgetPercent":90}
                        """)).andExpect(status().isNoContent());
        refreshInbox().andExpect(jsonPath("$.unread").value(2))
                .andExpect(jsonPath("$.settings.budgetPercent").value(90));
        mvc.perform(put(INBOX + "/settings").with(user(subject)).with(csrf()).contentType("application/json")
                .content("""
                        {"leadDays":1,"budgetPercent":80}
                        """)).andExpect(status().isNoContent());
        refreshInbox().andExpect(jsonPath("$.unread").value(4));
        automation.run();
        refreshInbox().andExpect(jsonPath("$.items.length()").value(4));
        position(bank, "92", "102");
        var notice = jdbc.queryForObject("select id from notifications where user_id=? and kind='RULE' and entity_id=?",
                Long.class, owner, rule);
        mvc.perform(post(INBOX + "/" + notice + "/read").with(user(other)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete(INBOX + "/" + notice).with(user(other)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(INBOX + "/" + notice + "/read").with(user(subject)).with(csrf())).andExpect(status().isNoContent());
        refreshInbox().andExpect(jsonPath("$.unread").value(3));
        mvc.perform(delete(INBOX + "/" + notice).with(user(subject)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(post(INBOX + "/read-all").with(user(subject)).with(csrf())).andExpect(status().isNoContent());
        refreshInbox().andExpect(jsonPath("$.unread").value(0)).andExpect(jsonPath("$.items.length()").value(3));
        position(bank, "92", "102");
        verifyBackup();
    }

    private long openInr(String name, String type, String opening) throws Exception {
        return id(mvc.perform(post("/api/v1/accounts").with(user(subject)).with(csrf())
                .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json").content("""
                        {"name":"%s","type":"%s","currency":"INR","openingBalance":"%s","openingDate":"2025-01-01"}
                        """.formatted(name, type, opening))).andExpect(status().isCreated()));
    }

    private void postInr(long accountId, String title, String type, String amount) throws Exception {
        long categoryId = jdbc.queryForObject("select id from categories where user_id=? and name=?",
                Long.class, owner, title);
        var request = """
                {"type":"%s","title":"%s","accountId":%d,"categoryId":%d,"date":"2025-01-02","amount":"%s"}
                """.formatted(type, title, accountId, categoryId, amount);
        var operation = UUID.randomUUID();
        long event = id(postEntry(operation, request).andExpect(status().isCreated()));
        postEntry(operation, request).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(event));
    }

    private long category(String type, long userId) {
        return jdbc.queryForObject("select min(id) from categories where user_id=? and type=?", Long.class, userId, type);
    }

    private String body(long category, String amount) {
        return """
                {"type":"%s","title":" Sample ","accountId":%d,"categoryId":%d,"date":"2025-01-01",
                 "amount":"%s","notes":" Synthetic "}
                """.formatted(category == income ? "INCOME" : "EXPENSE", account, category, amount);
    }

    private ResultActions postEntry(UUID operation, String body) throws Exception {
        return mvc.perform(post(PATH).with(user(subject)).with(csrf()).header("Idempotency-Key", operation)
                .contentType("application/json").content(body));
    }

    private long id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions action(long id, String action, int version) throws Exception {
        String date = action.equals("post") ? ",\"date\":\"2025-01-03\"" : "";
        return mvc.perform(post(PATH + "/" + id + "/" + action).with(user(subject)).with(csrf())
                .contentType("application/json").content("{\"version\":" + version + date + "}"));
    }

    private void position(long id, String actual, String projected) throws Exception {
        mvc.perform(get("/api/v1/accounts/" + id).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(actual))
                .andExpect(jsonPath("$.projectedBalance").value(projected));
    }

    private String outstanding(String payload, String status) {
        return payload.replaceFirst("\"date\":\"[0-9-]+\"", "\"status\":\"" + status + "\"");
    }

    private ResultActions edit(long event, int version, String draft) throws Exception {
        return mvc.perform(put(PATH + "/" + event).with(user(subject)).with(csrf())
                .contentType("application/json").content(draft.replace("{", "{\"version\":" + version + ",")));
    }

    private List<Long> effectIds(long event) {
        return jdbc.queryForList("select id from account_effects where transaction_id=? order by id", Long.class, event);
    }

    @Test
    void postedExpenseKeepsIdentityAndUsesOnlyTheLatestAmountAndAccount() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        long cash = openInr("Cash", "CASH", "5000");
        var draft = body(expense, "1000").replace("\"accountId\":" + account, "\"accountId\":" + bank);
        var created = postEntry(key, draft).andExpect(status().isCreated());
        long event = id(created);
        var timestamp = json.readTree(created.andReturn().getResponse().getContentAsString()).get("createdAt").asText();
        position(bank, "9000", "9000");
        edit(event, 0, draft.replace("1000", "1500")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(event)).andExpect(jsonPath("$.createdAt").value(timestamp))
                .andExpect(jsonPath("$.version").value(1)).andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.signedAmount").value("-1500"));
        position(bank, "8500", "8500");
        edit(event, 1, draft.replace("\"accountId\":" + bank, "\"accountId\":" + cash))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        position(bank, "10000", "10000");
        position(cash, "4000", "4000");
        assertThat(effectIds(event)).hasSize(1);
        postEntry(key, draft).andExpect(status().isOk()).andExpect(jsonPath("$.accountId").value(cash))
                .andExpect(jsonPath("$.id").value(event));
    }

    @Test
    void metadataAndReportingChangesKeepTheSignedRow() throws Exception {
        long child = id(mvc.perform(post("/api/v1/categories").with(user(subject)).with(csrf())
                .contentType("application/json").content("""
                        {"name":"Lunch","type":"EXPENSE","parentId":%d}
                        """.formatted(expense))).andExpect(status().isCreated()));
        long event = id(postEntry(key, body(expense, "5")).andExpect(status().isCreated()));
        var original = effectIds(event);
        var renamed = body(expense, "5.00").replace("Sample", "Lunch").replace("Synthetic", "Receipt");
        edit(event, 0, renamed).andExpect(status().isOk()).andExpect(jsonPath("$.notes").value("Receipt"));
        assertThat(effectIds(event)).isEqualTo(original);
        var recategorized = renamed.replace("\"categoryId\":" + expense, "\"categoryId\":" + child)
                .replace("2025-01-01", "2025-02-01");
        edit(event, 1, recategorized).andExpect(status().isOk()).andExpect(jsonPath("$.date").value("2025-02-01"))
                .andExpect(jsonPath("$.categoryId").value(child));
        assertThat(effectIds(event)).isEqualTo(original);
        position(account, "-26.5", "-26.5");
    }

    @Test
    void postedMovementsReplaceBothLegsIncludingOverpaymentAndAccountOnlyEdits() throws Exception {
        long a = openInr("Bank", "BANK", "10000");
        long b = openInr("Cash", "CASH", "2000");
        long c = openInr("Wallet", "WALLET", "0");
        long card = openInr("Card", "CREDIT_CARD", "-6000");
        long transfer = id(postEntry(key, movement("TRANSFER", a, b, "3000")).andExpect(status().isCreated()));
        edit(transfer, 0, movement("TRANSFER", a, b, "4000")).andExpect(status().isOk());
        position(a, "6000", "6000");
        position(b, "6000", "6000");
        long d = openInr("Savings", "BANK", "0");
        edit(transfer, 1, movement("TRANSFER", d, c, "4000")).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
        position(a, "10000", "10000");
        position(b, "2000", "2000");
        position(d, "-4000", "-4000");
        position(c, "4000", "4000");
        assertThat(effectIds(transfer)).hasSize(2);
        String type = "CREDIT_CARD_REPAYMENT";
        long payment = id(postEntry(UUID.randomUUID(), movement(type, a, card, "2000")).andExpect(status().isCreated()));
        edit(payment, 0, movement(type, a, card, "4000")).andExpect(status().isOk());
        position(a, "6000", "6000");
        position(card, "-2000", "-2000");
        edit(payment, 1, movement(type, a, card, "7000")).andExpect(status().isOk());
        position(a, "3000", "3000");
        position(card, "1000", "1000");
        checkTotals("6000");
        long secondCard = openInr("Second card", "CREDIT_CARD", "-1000");
        edit(payment, 2, movement(type, b, secondCard, "3000")).andExpect(status().isOk());
        position(a, "10000", "10000");
        position(card, "-6000", "-6000");
        position(b, "-1000", "-1000");
        position(secondCard, "2000", "2000");
        assertThat(effectIds(payment)).hasSize(2);
        checkTotals("5000");
    }

    @Test
    void rejectsWrongOwnerTypeStatusDatePrecisionAndInactiveSelections() throws Exception {
        String draft = body(income, "10");
        long event = id(postEntry(key, draft).andExpect(status().isCreated()));
        mvc.perform(put(PATH + "/" + event).with(user(other)).with(csrf()).contentType("application/json")
                .content(draft.replace("{", "{\"version\":0,"))).andExpect(status().isNotFound());
        for (String invalid : List.of(body(expense, "10"), body(income, "0"), body(income, "1.001"),
                draft.replace("2025-01-01", "2024-12-31"), draft.replace("2025-01-01", "2999-01-01"),
                draft.replace("{", "{\"status\":\"PENDING\","))) {
            edit(event, 0, invalid).andExpect(status().isBadRequest());
        }
        edit(event, 0, draft.replace("\"categoryId\":" + income, "\"categoryId\":" + expense))
                .andExpect(status().isConflict());
        long bank = openInr("Bank", "BANK", "100");
        long cash = openInr("Cash", "CASH", "0");
        long transfer = id(postEntry(UUID.randomUUID(), movement("TRANSFER", bank, cash, "5")).andExpect(status().isCreated()));
        edit(transfer, 0, movement("TRANSFER", bank, bank, "1")).andExpect(status().isBadRequest());
        edit(transfer, 0, movement("TRANSFER", bank, account, "1")).andExpect(status().isConflict());
        edit(transfer, 0, movement("TRANSFER", bank, cash, "1.001")).andExpect(status().isBadRequest());
        edit(transfer, 0, movement("TRANSFER", account, cash, "5")).andExpect(status().isConflict());
        long repayment = id(postEntry(UUID.randomUUID(), movement("CREDIT_CARD_REPAYMENT", bank,
                openInr("Card", "CREDIT_CARD", "-1"), "2")).andExpect(status().isCreated()));
        edit(repayment, 0, movement("CREDIT_CARD_REPAYMENT", bank, account, "2")).andExpect(status().isConflict());
        edit(transfer, 0, movement("TRANSFER", cash, bank, "5")).andExpect(status().isOk());
        edit(transfer, 0, movement("TRANSFER", bank, cash, "7")).andExpect(status().isConflict());
        position(bank, "103", "103");
        position(cash, "-5", "-5");
        jdbc.update("update accounts set archived=true where id=?", account);
        edit(event, 0, body(income, "12")).andExpect(status().isConflict());
        mvc.perform(get(PATH + "/" + event).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0));
        position(account, "-11.5", "-11.5");
        jdbc.update("update transaction_events set status='VOIDED' where id=?", event);
        edit(event, 0, draft).andExpect(status().isConflict());
    }

    @Test
    void failedReplacementCreditRestoresTheOriginalEventAndBothEffects() throws Exception {
        long a = openInr("Bank", "BANK", "100");
        long b = openInr("Cash", "CASH", "0");
        long event = id(postEntry(key, movement("TRANSFER", a, b, "5")).andExpect(status().isCreated()));
        var original = effectIds(event);
        jdbc.execute("alter table account_effects add constraint test_edit check (signed_amount <> 9)");
        try {
            edit(event, 0, movement("TRANSFER", a, b, "9")).andExpect(status().isInternalServerError());
        } finally {
            jdbc.execute("alter table account_effects drop constraint test_edit");
        }
        assertThat(effectIds(event)).isEqualTo(original);
        mvc.perform(get(PATH + "/" + event).with(user(subject))).andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.amount").value("5"));
        position(a, "95", "95");
        position(b, "5", "5");
    }

    @Test
    void concurrentEditsAndPostingShareOneVersionCheck() throws Exception {
        try (var pool = Executors.newFixedThreadPool(3)) {
            String draft = outstanding(body(income, "10"), "PENDING");
            long event = id(postEntry(key, draft).andExpect(status().isCreated()));
            var gate = new CountDownLatch(3);
            Callable<Integer> change = () -> {
                gate.countDown();
                assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                return edit(event, 0, draft.replace("\"status\":\"PENDING\",", "").replace("\"10\"", "\"20\""))
                        .andReturn().getResponse().getStatus();
            };
            var results = pool.invokeAll(List.of(change, change, () -> race(event, "post", gate)));
            assertThat(List.of(results.get(0).get(), results.get(1).get(), results.get(2).get()))
                    .containsExactlyInAnyOrder(200, 409, 409);
            assertThat(effectIds(event)).hasSize(1);
            if (results.get(2).get() == 200) position(account, "-11.5", "-11.5");
            else position(account, "-21.5", "-1.5");
        }
    }

    @Test
    void upcomingIncomeBecomesPendingThenPostsOnlyOnce() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        String plan = outstanding(body(income, "5000"), "UPCOMING").replace("\"accountId\":" + account, "\"accountId\":" + bank);
        postEntry(key, plan).andExpect(status().isBadRequest());
        String valid = plan.replace("{", "{\"expectedDate\":\"2025-01-02\",");
        long event = id(postEntry(key, valid).andExpect(status().isCreated())
                .andExpect(jsonPath("$.overdue").value(true)).andExpect(jsonPath("$.date").doesNotExist()));
        position(bank, "10000", "15000");
        action(event, "mark-pending", 0).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(event))
                .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.overdue").value(false));
        position(bank, "10000", "15000");
        action(event, "mark-pending", 1).andExpect(status().isConflict());
        action(event, "post", 0).andExpect(status().isConflict());
        action(event, "post", 1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.date").value("2025-01-03")).andExpect(jsonPath("$.expectedDate").value("2025-01-02"));
        position(bank, "15000", "15000");
        String updated = body(income, "4000").replace("\"accountId\":" + account, "\"accountId\":" + bank)
                .replace("2025-01-01", "2025-01-04");
        edit(event, 2, updated).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.date").value("2025-01-04")).andExpect(jsonPath("$.expectedDate").value("2025-01-02"));
        position(bank, "14000", "14000");
        postEntry(key, valid).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("POSTED"));
        for (var operation : List.of("post", "cancel", "mark-pending")) {
            action(event, operation, 3).andExpect(status().isConflict());
        }
    }

    @Test
    void pendingEditAndCancellationPreserveBalancesAndHistory() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        String expenseDraft = body(expense, "1000").replace("\"accountId\":" + account, "\"accountId\":" + bank);
        String pending = outstanding(expenseDraft, "PENDING");
        long event = id(postEntry(key, pending).andExpect(status().isCreated()));
        position(bank, "10000", "9000");
        String edit = pending.replace("\"status\":\"PENDING\"", "\"version\":0").replace("1000", "2000");
        mvc.perform(put(PATH + "/" + event).with(user(subject)).with(csrf()).contentType("application/json")
                .content(edit)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        position(bank, "10000", "8000");
        action(event, "cancel", 1).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        position(bank, "10000", "10000");
        mvc.perform(get(PATH + "/" + event).with(user(subject))).andExpect(jsonPath("$.amount").value("2000"));
        for (var operation : List.of("post", "cancel", "mark-pending")) {
            action(event, operation, 2).andExpect(status().isConflict());
        }
        mvc.perform(put(PATH + "/" + event).with(user(subject)).with(csrf()).contentType("application/json")
                .content(edit.replace("\"version\":0", "\"version\":2"))).andExpect(status().isConflict());
        long next = id(postEntry(UUID.randomUUID(), pending).andExpect(status().isCreated()));
        action(next, "post", 0).andExpect(status().isOk());
        position(bank, "9000", "9000");
        assertThat(jdbc.queryForObject("""
                select sum(amount) from transaction_events where user_id=? and kind='EXPENSE' and status='POSTED'
                """, BigDecimal.class, owner)).isEqualByComparingTo("1000");
    }

    @Test
    void postingRechecksDateEligibilityAndOwnerBeforeApplyingBothSides() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        long cash = openInr("Cash", "CASH", "0");
        long card = openInr("Card", "CREDIT_CARD", "-1200");
        for (long target : List.of(cash, card)) {
            String kind = target == card ? "CREDIT_CARD_REPAYMENT" : "TRANSFER";
            String plan = outstanding(movement(kind, bank, target, "1000"), "UPCOMING")
                    .replace("{", "{\"expectedDate\":\"2999-01-01\",");
            long event = id(postEntry(UUID.randomUUID(), plan).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.overdue").value(false)));
            String path = PATH + "/" + event + "/post";
            for (var input : List.of("{}", "{\"version\":0}", "{\"version\":0,\"date\":\"2999-01-01\"}",
                    "{\"version\":0,\"date\":\"2024-12-31\"}")) {
                mvc.perform(post(path).with(user(subject)).with(csrf()).contentType("application/json")
                        .content(input)).andExpect(status().isBadRequest());
            }
            mvc.perform(post(path).with(user(other)).with(csrf()).contentType("application/json")
                    .content("{\"version\":0,\"date\":\"2025-01-02\"}")).andExpect(status().isNotFound());
            jdbc.update("update accounts set archived=true where id=?", target);
            action(event, "post", 0).andExpect(status().isConflict());
            position(target, target == cash ? "0" : "-1200", target == cash ? "1000" : "-200");
            jdbc.update("update accounts set archived=false where id=?", target);
            action(event, "post", 0).andExpect(status().isOk());
            balance(target, target == cash ? "1000" : "-200");
        }
        position(bank, "8000", "8000");
    }

    @Test
    void upcomingEditsChangeOnlyProjectionsAndRequireCurrentVersion() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        String plan = outstanding(body(expense, "10.25"), "UPCOMING")
                .replace("{", "{\"expectedDate\":\"2025-01-02\",");
        long event = id(postEntry(key, plan).andExpect(status().isCreated()));
        String path = PATH + "/" + event;
        String replacement = plan.replace("\"status\":\"UPCOMING\"", "\"version\":0")
                .replace("\"accountId\":" + account, "\"accountId\":" + bank);
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json")
                .content(plan.replace("{", "{\"version\":0,"))).andExpect(status().isBadRequest());
        mvc.perform(put(path).with(user(other)).with(csrf()).contentType("application/json")
                .content(replacement)).andExpect(status().isNotFound());
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json")
                .content(replacement)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        position(account, "-21.5", "-21.5");
        position(bank, "10000", "9989.75");
        action(event, "post", 0).andExpect(status().isConflict());
        jdbc.update("update categories set archived=true where id=?", expense);
        action(event, "post", 1).andExpect(status().isConflict());
        position(bank, "10000", "9989.75");
        action(event, "cancel", 1).andExpect(status().isOk());
        position(bank, "10000", "10000");
        postEntry(key, plan).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void failedStatusWriteLeavesBothSidesProjectedAndRetryable() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        long cash = openInr("Cash", "CASH", "0");
        long event = id(postEntry(key, outstanding(movement("TRANSFER", bank, cash, "1000"), "PENDING"))
                .andExpect(status().isCreated()));
        jdbc.execute("alter table transaction_events add constraint test_post check (id <> " + event + " or status <> 'POSTED')");
        try {
            action(event, "post", 0).andExpect(status().isInternalServerError());
            position(bank, "10000", "9000");
            position(cash, "0", "1000");
            mvc.perform(get(PATH + "/" + event).with(user(subject))).andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.version").value(0)).andExpect(jsonPath("$.date").doesNotExist());
        } finally {
            jdbc.execute("alter table transaction_events drop constraint test_post");
        }
        action(event, "post", 0).andExpect(status().isOk());
        position(bank, "9000", "9000");
        position(cash, "1000", "1000");
    }

    @Test
    void concurrentPostersAndCancellationHaveOneWinner() throws Exception {
        try (var pool = Executors.newFixedThreadPool(3)) {
            long event = id(postEntry(key, outstanding(body(expense, "10"), "PENDING")).andExpect(status().isCreated()));
            var gate = new CountDownLatch(3);
            Callable<Integer> postOnce = () -> race(event, "post", gate);
            var results = pool.invokeAll(List.of(postOnce, postOnce, () -> race(event, "cancel", gate)));
            assertThat(List.of(results.get(0).get(), results.get(1).get(), results.get(2).get()))
                    .containsExactlyInAnyOrder(200, 409, 409);
            var state = jdbc.queryForObject("select status from transaction_events where id=?", String.class, event);
            assertThat(state).isIn("POSTED", "CANCELLED");
            String actual = state.equals("POSTED") ? "-31.5" : "-21.5";
            position(account, actual, actual);
        }
    }

    private ResultActions refund(long id, int version, String amount, UUID operation) throws Exception {
        return mvc.perform(post(PATH + "/" + id + "/refunds").with(user(subject)).with(csrf())
                .header("Idempotency-Key", operation).contentType("application/json").content("""
                        {"version":%d,"amount":"%s","date":"2025-02-01","notes":"Return"}
                        """.formatted(version, amount)));
    }

    private void netExpense(String expected) {
        assertThat(jdbc.queryForObject("""
                select coalesce(sum(case when kind='EXPENSE' then amount else -amount end), 0)
                from transaction_events where user_id=? and status='POSTED' and kind in ('EXPENSE','REFUND')
                """, BigDecimal.class, owner)).isEqualByComparingTo(expected);
        assertThat(jdbc.queryForObject("""
                select count(*) from transaction_events where user_id=? and kind='INCOME'
                """, Long.class, owner)).isZero();
    }

    @Test
    void multipleRefundsRestoreCapacityAndVoidingPreservesTheOriginal() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        var draft = body(expense, "2000").replace("\"accountId\":" + account, "\"accountId\":" + bank);
        long original = id(postEntry(key, draft).andExpect(status().isCreated()));
        var rows = effectIds(original);
        position(bank, "8000", "8000");
        netExpense("2000");

        var operation = UUID.randomUUID();
        long first = id(refund(original, 0, "500", operation).andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalExpenseId").value(original)).andExpect(jsonPath("$.type").value("REFUND"))
                .andExpect(jsonPath("$.accountId").value(bank)).andExpect(jsonPath("$.categoryId").value(expense))
                .andExpect(jsonPath("$.date").value("2025-02-01")).andExpect(jsonPath("$.signedAmount").value("500")));
        refund(original, 0, "500.00", operation).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first));
        refund(original, 0, "501", operation).andExpect(status().isConflict());
        position(bank, "8500", "8500");
        long label = tag(subject, "Trip");
        edit(original, 1, tagged(draft, label)).andExpect(status().isConflict());
        mvc.perform(get(PATH + "/" + original).with(user(subject))).andExpect(jsonPath("$.tags").isEmpty());
        netExpense("1500");
        var byMonth = jdbc.queryForList("""
                select sum(e.signed_amount) from transaction_events t
                join account_effects e on e.transaction_id=t.id
                where t.user_id=? and t.kind in ('EXPENSE','REFUND') and t.status='POSTED'
                group by date_trunc('month',t.transaction_date) order by 1
                """, BigDecimal.class, owner);
        assertThat(byMonth).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("-2000"), new BigDecimal("500"));
        long second = id(refund(original, 1, "1000", UUID.randomUUID()).andExpect(status().isCreated()));
        refund(original, 2, "600", UUID.randomUUID()).andExpect(status().isConflict());
        mvc.perform(get(PATH + "/" + original).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.refundedAmount").value("1500")).andExpect(jsonPath("$.refundableAmount").value("500"));
        position(bank, "9500", "9500");
        netExpense("500");

        action(original, "void", 2).andExpect(status().isConflict());
        edit(first, 0, draft).andExpect(status().isConflict());
        edit(original, 2, draft.replace("2000", "3000")).andExpect(status().isConflict());
        long otherBank = openInr("Other bank", "BANK", "0");
        long otherCategory = jdbc.queryForObject("select max(id) from categories where user_id=? and type='EXPENSE'",
                Long.class, owner);
        assertThat(otherCategory).isNotEqualTo(expense);
        edit(original, 2, draft.replace("accountId\":" + bank, "accountId\":" + otherBank)).andExpect(status().isConflict());
        edit(original, 2, draft.replace("categoryId\":" + expense, "categoryId\":" + otherCategory)).andExpect(status().isConflict());
        edit(original, 2, draft.replace("2025-01-01", "2025-01-03")).andExpect(status().isConflict());
        edit(original, 2, draft.replace("Sample", "Receipt")).andExpect(status().isOk());
        jdbc.execute("alter table transaction_events add constraint test_void check (id <> " + first + " or status <> 'VOIDED')");
        try {
            action(first, "void", 0).andExpect(status().isInternalServerError());
            position(bank, "9500", "9500");
            action(original, "void", 3).andExpect(status().isConflict());
        } finally {
            jdbc.execute("alter table transaction_events drop constraint test_void");
        }
        action(first, "void", 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VOIDED"));
        action(first, "void", 1).andExpect(status().isConflict());
        action(second, "void", 0).andExpect(status().isOk());
        position(bank, "8000", "8000");
        netExpense("2000");
        mvc.perform(get(PATH + "/" + original).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.refundableAmount").value("2000"));
        action(original, "void", 5).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Receipt"))
                .andExpect(jsonPath("$.date").value("2025-01-01")).andExpect(jsonPath("$.status").value("VOIDED"));
        action(original, "post", 6).andExpect(status().isConflict());
        refund(original, 6, "1", UUID.randomUUID()).andExpect(status().isConflict());
        assertThat(effectIds(original)).isEqualTo(rows);
        position(bank, "10000", "10000");
        netExpense("0");
        verifyBackup();
    }

    @Test
    void cardRefundsAreDatedCreditsAndRejectInvalidOrForeignRequests() throws Exception {
        long original = id(postEntry(key, body(expense, "10.50")).andExpect(status().isCreated()));
        for (var amount : List.of("0", "0.001", "-1")) {
            refund(original, 0, amount, UUID.randomUUID()).andExpect(status().isBadRequest());
        }
        for (var date : List.of("2024-12-31", "2099-01-01")) {
            mvc.perform(post(PATH + "/" + original + "/refunds").with(user(subject)).with(csrf())
                    .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json")
                    .content("{\"version\":0,\"amount\":\"1\",\"date\":\"" + date + "\"}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(PATH + "/" + original + "/refunds").with(user(other)).with(csrf())
                .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json")
                .content("{\"version\":0,\"amount\":\"1\",\"date\":\"2025-01-02\"}")).andExpect(status().isNotFound());
        mvc.perform(post(PATH + "/" + original + "/void").with(user(other)).with(csrf())
                .contentType("application/json").content("{\"version\":0}")).andExpect(status().isNotFound());
        position(account, "-32", "-32");
        long refund = id(refund(original, 0, "10.5", UUID.randomUUID()).andExpect(status().isCreated()));
        position(account, "-21.5", "-21.5");
        refund(original, 1, "0.01", UUID.randomUUID()).andExpect(status().isConflict());
        refund(refund, 0, "1", UUID.randomUUID()).andExpect(status().isConflict());
        action(refund, "void", 0).andExpect(status().isOk());
        position(account, "-32", "-32");
        refund(original, 2, "10.50", UUID.randomUUID()).andExpect(status().isCreated());
        position(account, "-21.5", "-21.5");
    }

    @Test
    void voidReversesIncomeAndBothMovementLegsOnlyOnce() throws Exception {
        long bank = openInr("Bank", "BANK", "100");
        long cash = openInr("Cash", "CASH", "0");
        long card = openInr("Card", "CREDIT_CARD", "-10");
        for (var type : List.of("TRANSFER", "CREDIT_CARD_REPAYMENT")) {
            boolean transfer = type.equals("TRANSFER");
            long target = transfer ? cash : card;
            long event = id(postEntry(UUID.randomUUID(), movement(type, bank, target, "25")).andExpect(status().isCreated()));
            refund(event, 0, "1", UUID.randomUUID()).andExpect(status().isConflict());
            action(event, "void", 0).andExpect(status().isOk());
            action(event, "void", 1).andExpect(status().isConflict());
            assertThat(effectIds(event)).hasSize(2);
            position(bank, "100", "100");
            balance(target, transfer ? "0" : "-10");
        }
        long event = id(postEntry(key, body(income, "2")).andExpect(status().isCreated()));
        action(event, "void", 0).andExpect(status().isOk());
        position(account, "-21.5", "-21.5");
        long pending = id(postEntry(UUID.randomUUID(), outstanding(body(expense, "1"), "PENDING")));
        action(pending, "void", 0).andExpect(status().isConflict());
        refund(pending, 0, "1", UUID.randomUUID()).andExpect(status().isConflict());
        long opening = jdbc.queryForObject("select min(id) from transaction_events where user_id=?", Long.class, owner);
        action(opening, "void", 0).andExpect(status().isConflict());
    }

    @Test
    void simultaneousRefundsCannotExceedTheExpense() throws Exception {
        long original = id(postEntry(key, body(expense, "10")).andExpect(status().isCreated()));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(2);
            Callable<Integer> attempt = () -> {
                gate.countDown();
                assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                return refund(original, 0, "6", UUID.randomUUID()).andReturn().getResponse().getStatus();
            };
            var results = pool.invokeAll(List.of(attempt, attempt));
            assertThat(List.of(results.getFirst().get(), results.getLast().get())).containsExactlyInAnyOrder(201, 409);
        }
        position(account, "-25.5", "-25.5");
        refund(original, 1, "4.01", UUID.randomUUID()).andExpect(status().isConflict());
        refund(original, 1, "4", UUID.randomUUID()).andExpect(status().isCreated());
    }

    @Test
    void failedRefundInsertRestoresExpenseVersionAndCapacity() throws Exception {
        long original = id(postEntry(key, body(expense, "10")).andExpect(status().isCreated()));
        var operation = UUID.randomUUID();
        jdbc.execute("alter table account_effects add constraint test_refund check (signed_amount <> 8.99) not valid");
        try {
            refund(original, 0, "8.99", operation).andExpect(status().isInternalServerError());
            position(account, "-31.5", "-31.5");
        } finally {
            jdbc.execute("alter table account_effects drop constraint test_refund");
        }
        refund(original, 0, "8.99", operation).andExpect(status().isCreated());
    }

    private int race(long event, String action, CountDownLatch gate) throws Exception {
        gate.countDown();
        assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
        return action(event, action, 0).andReturn().getResponse().getStatus();
    }

    @Test
    void validatesEachOwnerAndTheLaterOpeningInEitherDirection() throws Exception {
        long bank = openInr("Bank", "BANK", "10");
        long late = id(mvc.perform(post("/api/v1/accounts").with(user(subject)).with(csrf())
                .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json").content("""
                        {"name":"Cash","type":"CASH","currency":"INR","openingBalance":"2","openingDate":"2025-01-03"}
                        """)).andExpect(status().isCreated()));
        long foreign = id(mvc.perform(post("/api/v1/accounts").with(user(other)).with(csrf())
                .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json").content("""
                        {"name":"Wallet","type":"WALLET","currency":"INR","openingBalance":"1","openingDate":"2025-01-01"}
                        """)).andExpect(status().isCreated()));
        for (String invalid : List.of(movement("TRANSFER", bank, late, "1"), movement("TRANSFER", late, bank, "1"),
                body(expense, "1").replace("{", "{\"destinationAccountId\":" + bank + ","))) {
            postEntry(key, invalid).andExpect(status().isBadRequest());
        }
        postEntry(key, movement("TRANSFER", bank, foreign, "1")).andExpect(status().isNotFound());
        postEntry(key, movement("TRANSFER", foreign, bank, "1")).andExpect(status().isNotFound());
        postEntry(key, movement("TRANSFER", late, bank, "1").replace("2025-01-02", "2025-01-03"))
                .andExpect(status().isCreated());
        balance(bank, "11");
        balance(late, "1");
    }

    private String movement(String type, long from, long to, String amount) {
        return """
                {"type":"%s","title":"Move","accountId":%d,"destinationAccountId":%d,"date":"2025-01-02","amount":"%s"}
                """.formatted(type, from, to, amount);
    }

    private void balance(long id, String expected) throws Exception {
        mvc.perform(get("/api/v1/accounts/" + id).with(user(subject)))
                .andExpect(jsonPath("$.balance").value(expected))
                .andExpect(jsonPath("$.canCorrectOpening").value(false));
    }

    @Test
    void transferIsOneEventWithTwoAccountHistoriesAndNoOrdinaryFlow() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        long cash = openInr("Cash", "CASH", "2000");
        String draft = movement("TRANSFER", bank, cash, "3000");
        long event = id(postEntry(key, draft).andExpect(status().isCreated())
                .andExpect(jsonPath("$.signedAmount").value("-3000"))
                .andExpect(jsonPath("$.destinationSignedAmount").value("3000"))
                .andExpect(jsonPath("$.categoryId").doesNotExist()));
        postEntry(key, draft).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(event));
        postEntry(key, movement("TRANSFER", bank, openInr("Wallet", "WALLET", "0"), "3000"))
                .andExpect(status().isConflict());
        balance(bank, "7000");
        balance(cash, "5000");
        mvc.perform(get(PATH + "?size=1").with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.items[0].id").value(event))
                .andExpect(jsonPath("$.items[0].destinationAccountName").value("Cash"));
        mvc.perform(get(PATH + "/" + event).with(user(subject)))
                .andExpect(jsonPath("$.accountId").value(bank))
                .andExpect(jsonPath("$.destinationAccountId").value(cash));
        mvc.perform(get(PATH + "/" + event).with(user(other))).andExpect(status().isNotFound());
        for (long id : List.of(bank, cash)) {
            mvc.perform(get("/api/v1/accounts/" + id + "/transactions").with(user(subject)))
                    .andExpect(jsonPath("$.items[0].id").value(event))
                    .andExpect(jsonPath("$.items[0].signedAmount").value(id == bank ? "-3000" : "3000"));
        }
        assertThat(jdbc.queryForObject("select count(*) from account_effects where transaction_id=?", Long.class, event))
                .isEqualTo(2);
        checkTotals("12000");
    }

    private void checkTotals(String position) throws Exception {
        mvc.perform(get("/api/v1/accounts").with(user(subject)))
                .andExpect(jsonPath("$.totals[0].currency").value("INR"))
                .andExpect(jsonPath("$.totals[0].balance").value(position));
        assertThat(jdbc.queryForObject("""
                select count(*) from transaction_events where user_id=? and kind in ('INCOME','EXPENSE')
                """, Long.class, owner)).isZero();
    }

    @Test
    void cardRepaymentReducesDebtThenCreatesCreditEvenWhenSourceGoesNegative() throws Exception {
        long card = openInr("Card", "CREDIT_CARD", "-6000");
        long bank = openInr("Bank", "BANK", "10000");
        record Payment(String amount, String sourceBalance, String cardBalance) {}
        for (var step : List.of(new Payment("4000", "6000", "-2000"), new Payment("2000", "4000", "0"),
                new Payment("5000", "-1000", "5000"))) {
            postEntry(UUID.randomUUID(), movement("CREDIT_CARD_REPAYMENT", bank, card, step.amount()))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.destinationSignedAmount").value(step.amount()));
            balance(bank, step.sourceBalance());
            balance(card, step.cardBalance());
            checkTotals("4000");
        }
        verifyBackup();
    }

    @Test
    void rejectsInvalidPairsWithoutReservingTheKey() throws Exception {
        long bank = openInr("Bank", "BANK", "10000");
        long cash = openInr("Cash", "CASH", "0");
        long card = openInr("Card", "CREDIT_CARD", "-2000");
        String draft = movement("CREDIT_CARD_REPAYMENT", bank, card, "3000");
        for (String invalid : List.of(movement("TRANSFER", bank, bank, "1"),
                draft.replace("\"accountId\":" + bank + ",", ""), draft.replace("\"destinationAccountId\":" + card + ",", ""),
                draft.replace("{", "{\"categoryId\":" + expense + ","), draft.replace("3000", "0"),
                draft.replace("3000", "-1"), draft.replace("3000", "0.001"))) {
            postEntry(key, invalid).andExpect(status().isBadRequest());
        }
        for (String conflict : List.of(movement("TRANSFER", bank, card, "1"),
                movement("TRANSFER", card, bank, "1"), movement("CREDIT_CARD_REPAYMENT", bank, cash, "1"),
                movement("CREDIT_CARD_REPAYMENT", bank, account, "1"))) {
            postEntry(key, conflict).andExpect(status().isConflict());
        }
        mvc.perform(post(PATH).with(user(other)).with(csrf()).header("Idempotency-Key", key)
                .contentType("application/json").content(draft)).andExpect(status().isNotFound());
        jdbc.update("update accounts set archived=true where id=?", card);
        postEntry(key, draft).andExpect(status().isConflict());
        jdbc.update("update accounts set archived=false where id=?", card);
        postEntry(key, draft).andExpect(status().isCreated());
        balance(bank, "7000");
        balance(card, "1000");
        checkTotals("8000");
    }

    @Test
    void creditFailureRollsBackDebitAndRetryCanRaceOppositeTransfer() throws Exception {
        long a = openInr("Bank", "BANK", "10");
        long b = openInr("Cash", "CASH", "0");
        var draft = movement("TRANSFER", a, b, "9");
        jdbc.execute("alter table account_effects add constraint test_credit check (signed_amount <> 9)");
        try {
            postEntry(key, draft).andExpect(status().isInternalServerError());
            for (String table : List.of("transaction_events", "account_effects")) {
                assertThat(jdbc.queryForObject("select count(*) from " + table + " where user_id=?", Long.class, owner))
                        .isEqualTo(3);
            }
        } finally {
            jdbc.execute("alter table account_effects drop constraint test_credit");
        }
        try (var pool = Executors.newFixedThreadPool(3)) {
            var ready = new CountDownLatch(3);
            Callable<Integer> forward = () -> concurrentPost(ready, key, draft);
            Callable<Integer> reverse = () -> concurrentPost(ready, UUID.randomUUID(), movement("TRANSFER", b, a, "2"));
            var results = pool.invokeAll(List.of(forward, reverse, forward), 15, TimeUnit.SECONDS);
            assertThat(List.of(results.get(0).get(), results.get(1).get(), results.get(2).get()))
                    .containsExactlyInAnyOrder(200, 201, 201);
        }
        balance(a, "3");
        balance(b, "7");
    }

    private int concurrentPost(CountDownLatch ready, UUID operation, String draft) throws Exception {
        ready.countDown();
        if (!ready.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out");
        return postEntry(operation, draft).andReturn().getResponse().getStatus();
    }

    @Test
    void postsBothSignsAndPagesByDateThenId() throws Exception {
        long first = id(postEntry(key, body(income, "0.10")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.signedAmount").value("0.1")).andExpect(jsonPath("$.status").value("POSTED")));
        long child = id(mvc.perform(post("/api/v1/categories").with(user(subject)).with(csrf())
                .contentType("application/json").content("""
                        {"name":"Lunch","type":"EXPENSE","parentId":%d}
                        """.formatted(expense))).andExpect(status().isCreated()));
        var result = postEntry(UUID.randomUUID(), body(child, "0.29")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value("0.29")).andExpect(jsonPath("$.signedAmount").value("-0.29"))
                .andExpect(jsonPath("$.categoryName").value("Lunch")).andExpect(jsonPath("$.accountName").value("Travel"))
                .andExpect(jsonPath("$.currency").value("USD")).andExpect(jsonPath("$.notes").value("Synthetic"));
        long last = id(result);
        result.andExpect(header().string("Location", PATH + "/" + last));
        mvc.perform(get("/api/v1/accounts/" + account).with(user(subject)))
                .andExpect(jsonPath("$.balance").value("-21.69")).andExpect(jsonPath("$.canCorrectOpening").value(false));
        mvc.perform(get("/api/v1/accounts/" + account + "/transactions").with(user(subject)))
                .andExpect(jsonPath("$.items[0].kind").value("EXPENSE")).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get(PATH + "?size=2").with(user(subject))).andExpect(jsonPath("$.items[0].id").value(last))
                .andExpect(jsonPath("$.items[1].id").value(first)).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get(PATH + "?size=2&page=1").with(user(subject)))
                .andExpect(jsonPath("$.items[0].type").value("OPENING_BALANCE"))
                .andExpect(jsonPath("$.items[0].signedAmount").value("-21.5"));
        mvc.perform(get(PATH + "/" + last).with(user(subject))).andExpect(jsonPath("$.title").value("Sample"));
        mvc.perform(get(PATH + "/" + last).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(get(PATH).with(user(other))).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void validatesInputsAndOwnershipBeforeWriting() throws Exception {
        String valid = body(expense, "1.25");
        for (String bad : List.of("0", "-1", "2.001", "1e3", ".1", "1000000000000000")) {
            postEntry(key, body(expense, bad)).andExpect(status().isBadRequest());
        }
        for (String bad : List.of(valid.replace("\"EXPENSE\"", "1"), valid.replace(" Sample ", " "),
                valid.replace("\"2025-01-01\"", "[2025,1,1]"), valid.replace("2025-01-01", "2025-02-29"),
                valid.replace("Synthetic", "N".repeat(1001)), valid.replace("{", "{\"status\":\"VOIDED\","),
                valid.replace("{", "{\"userId\":1,"), valid.replace("Sample", "a".repeat(121)),
                valid.replace("2025-01-01", "2024-12-31"), valid.replace("2025-01-01", "2999-01-01"),
                valid.replace("EXPENSE", "OPENING_BALANCE"), valid.replace("\"1.25\"", "1.25"),
                valid.replace("{", "{\"currency\":\"USD\","), valid.replace("{", "{\"signedAmount\":\"1\","))) {
            postEntry(key, bad).andExpect(status().isBadRequest());
        }
        mvc.perform(post(PATH).with(user(subject)).with(csrf()).contentType("application/json").content(valid))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).with(user(subject)).header("Idempotency-Key", key)
                .contentType("application/json").content(valid)).andExpect(status().isForbidden());
        postEntry(key, valid.replace("EXPENSE", "INCOME")).andExpect(status().isConflict());
        postEntry(key, body(category("EXPENSE", identities.provision("local", other, "Other", null).getId()), "1"))
                .andExpect(status().isNotFound());
        mvc.perform(post(PATH).with(user(other)).with(csrf()).header("Idempotency-Key", key)
                .contentType("application/json").content(valid)).andExpect(status().isNotFound());
        for (String query : List.of("size=101", "page=-1", "size=1&size=2", "sort=id")) {
            mvc.perform(get(PATH + "?" + query).with(user(subject))).andExpect(status().isBadRequest());
        }
        postEntry(key, valid).andExpect(status().isCreated());
    }

    @Test
    void appliesOwnerLocalCutoffAndCanonicalRetry() throws Exception {
        for (String zone : List.of("Pacific/Kiritimati", "Pacific/Pago_Pago")) {
            jdbc.update("update user_preferences set timezone=? where user_id=?", zone, owner);
            var today = LocalDate.now(ZoneId.of(zone));
            var operation = UUID.randomUUID();
            String draft = body(expense, "2.30");
            postEntry(operation, draft.replace("2025-01-01", today.plusDays(1).toString()))
                    .andExpect(status().isBadRequest());
            String valid = draft.replace("2025-01-01", today.toString());
            long event = id(postEntry(operation, valid).andExpect(status().isCreated()));
            postEntry(operation, valid.replace(" Sample ", "Sample").replace("2.30", "2.3"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(event));
            postEntry(operation, valid.replace("2.30", "2.300")).andExpect(status().isBadRequest());
            postEntry(operation, valid.replace("Synthetic", "New note")).andExpect(status().isConflict());
        }
    }

    @Test
    void concurrentDuplicatesAndArchivedReplaysKeepOneEffect() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var ready = new CountDownLatch(2);
            Callable<Integer> submit = () -> {
                ready.countDown();
                if (!ready.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out");
                return postEntry(key, body(expense, "1.20")).andReturn().getResponse().getStatus();
            };
            var calls = pool.invokeAll(List.of(submit, submit));
            assertThat(List.of(calls.get(0).get(), calls.get(1).get())).containsExactlyInAnyOrder(200, 201);
        }
        assertThat(jdbc.queryForObject("select count(*) from account_effects where user_id=?", Long.class, owner)).isEqualTo(2);
        for (String path : List.of("/categories/" + expense, "/accounts/" + account)) {
            mvc.perform(post("/api/v1" + path + "/archive").with(user(subject)).with(csrf())
                    .contentType("application/json").content("{\"version\":0}")).andExpect(status().isOk());
            postEntry(UUID.randomUUID(), body(expense, "1.2")).andExpect(status().isConflict());
            postEntry(key, body(expense, "1.2")).andExpect(status().isOk());
            postEntry(key, body(expense, "2")).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("BUSINESS_CONFLICT"));
        }
    }

    @Test
    void archiveWinningEitherLockPreventsPosting() throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            for (String table : List.of("categories", "accounts")) {
                var started = new CountDownLatch(1);
                var call = transactions.execute(status -> {
                    jdbc.update("update " + table + " set archived=true where id=? and user_id=?",
                            table.equals("accounts") ? account : expense, owner);
                    var pending = pool.submit(() -> {
                        started.countDown();
                        return postEntry(key, body(expense, "4"));
                    });
                    try {
                        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                        assertThatThrownBy(() -> pending.get(200, TimeUnit.MILLISECONDS))
                                .isInstanceOf(java.util.concurrent.TimeoutException.class);
                    } catch (InterruptedException interrupted) {
                        throw new AssertionError(interrupted);
                    }
                    return pending;
                });
                call.get(5, TimeUnit.SECONDS).andExpect(status().isConflict());
                jdbc.update("update " + table + " set archived=false where user_id=?", owner);
            }
        }
        assertThat(jdbc.queryForObject("select count(*) from transaction_events where user_id=?", Long.class, owner)).isOne();
        postEntry(key, body(expense, "4")).andExpect(status().isCreated());
    }

    @Test
    void failedEffectRollsBackEventAndLeavesKeyRetryable() throws Exception {
        jdbc.execute("alter table account_effects add constraint test_failure check (signed_amount <> -9)");
        try {
            postEntry(key, body(expense, "9")).andExpect(status().isInternalServerError());
            assertThat(jdbc.queryForObject("select count(*) from transaction_events where user_id=?", Long.class, owner))
                    .isOne();
        } finally {
            jdbc.execute("alter table account_effects drop constraint test_failure");
        }
        postEntry(key, body(expense, "9")).andExpect(status().isCreated());
    }

    private long tag(String who, String name) throws Exception {
        return id(mvc.perform(post("/api/v1/tags").with(user(who)).with(csrf())
                .contentType("application/json").content(json.writeValueAsString(java.util.Map.of("name", name))))
                .andExpect(status().isCreated()));
    }

    private String tagged(String draft, Long... ids) {
        return draft.replace("{", "{\"tagIds\":" + List.of(ids) + ",");
    }

    @Test
    void tagsArePrivateReusableAndIndependentOfFinancialEffects() throws Exception {
        var tags = "/api/v1/tags";
        mvc.perform(get(tags)).andExpect(status().isUnauthorized());
        mvc.perform(post(tags).with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"name\":\"   \"}")).andExpect(status().isBadRequest());
        long food = tag(subject, " Food ");
        long travel = tag(subject, "Trip");
        long foreign = tag(other, "Food");
        mvc.perform(post(tags).with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"name\":\"food\"}")).andExpect(status().isConflict());
        mvc.perform(get(tags).with(user(subject))).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Food"));
        mvc.perform(put(tags + "/" + travel).with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"name\":\"FOOD\"}")).andExpect(status().isConflict());
        mvc.perform(put(tags + "/" + food).with(user(other)).with(csrf()).contentType("application/json")
                .content("{\"name\":\"Other\"}")).andExpect(status().isNotFound());
        mvc.perform(delete(tags + "/" + food).with(user(other)).with(csrf())).andExpect(status().isNotFound());
        String draft = body(expense, "10");
        postEntry(key, tagged(draft, food, food)).andExpect(status().isBadRequest());
        postEntry(key, tagged(draft, foreign)).andExpect(status().isNotFound());
        long event = id(postEntry(key, tagged(draft, food, travel)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.tags.length()").value(2)));
        postEntry(key, tagged(draft, travel, food)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(event));
        postEntry(key, tagged(draft, travel)).andExpect(status().isConflict());
        var effects = effectIds(event);
        edit(event, 0, tagged(draft, foreign)).andExpect(status().isNotFound());
        edit(event, 0, tagged(draft, food)).andExpect(status().isOk()).andExpect(jsonPath("$.tags.length()").value(1));
        mvc.perform(put(tags + "/" + food).with(user(subject)).with(csrf()).contentType("application/json")
                .content("{\"name\":\" Meals \"}")).andExpect(status().isOk());
        mvc.perform(get(PATH + "/" + event).with(user(subject))).andExpect(jsonPath("$.tags[0].name").value("Meals"));
        mvc.perform(delete(tags + "/" + food).with(user(subject)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(PATH + "/" + event).with(user(subject))).andExpect(jsonPath("$.tags").isEmpty());
        assertThat(effectIds(event)).isEqualTo(effects);
        position(account, "-31.5", "-31.5");
        action(event, "void", 1).andExpect(status().isOk());
        edit(event, 2, tagged(draft, travel)).andExpect(status().isConflict());
        position(account, "-21.5", "-21.5");
        verifyBackup();
    }

    @Test
    void filtersAndPagesDistinctOwnedEventsWithStableTies() throws Exception {
        long a = tag(subject, "Trip");
        long b = tag(subject, "Meals");
        long bank = openInr("Bank", "BANK", "100");
        long cash = openInr("Cash", "CASH", "0");
        String draft = tagged(movement("TRANSFER", bank, cash, "20"), a, b);
        long first = id(postEntry(key, draft).andExpect(status().isCreated()));
        long second = id(postEntry(UUID.randomUUID(), draft).andExpect(status().isCreated()));
        postEntry(UUID.randomUUID(), tagged(body(expense, "12"), a)).andExpect(status().isCreated());
        String query = PATH + "?tagId=" + a + "&tagId=" + b + "&accountId=" + bank + "&accountId=" + cash
                + "&type=TRANSFER&type=INCOME&status=POSTED&from=2025-01-02&to=2025-01-02&size=1&search=mOV";
        mvc.perform(get(query).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.items[0].id").value(second))
                .andExpect(jsonPath("$.items[0].tags.length()").value(2));
        mvc.perform(get(query + "&page=1").with(user(subject))).andExpect(jsonPath("$.items[0].id").value(first));
        for (long leg : List.of(bank, cash)) {
            mvc.perform(get(PATH + "?accountId=" + leg + "&type=TRANSFER&sort=amount&direction=asc").with(user(subject)))
                    .andExpect(jsonPath("$.items[0].id").value(first)).andExpect(jsonPath("$.totalElements").value(2));
        }
        mvc.perform(get(PATH + "?search=NtHet&categoryId=" + expense + "&sort=createdAt").with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(query).with(user(other))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(PATH + "?tagId=" + a + "&categoryId=" + income).with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(PATH).with(user(subject)).param("search", "  ")).andExpect(jsonPath("$.totalElements").value(6));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        for (String invalid : List.of("sort=id", "direction=up", "type=unknown", "status=NO", "accountId=0",
                "tagId=-1", "categoryId=x", "from=2025-02-29", "to=2024-01-01&from=2025-01-01", "size=101")) {
            mvc.perform(get(PATH + "?" + invalid).with(user(subject))).andExpect(status().isBadRequest());
        }
    }

    @Test
    void expectedDateGivesWayToActualDateOnPosting() throws Exception {
        var draft = outstanding(body(expense, "5"), "UPCOMING").replace("{", "{\"expectedDate\":\"2025-02-10\",");
        long event = id(postEntry(key, draft).andExpect(status().isCreated()));
        var february = PATH + "?from=2025-02-01&to=2025-02-28";
        mvc.perform(get(february).with(user(subject))).andExpect(jsonPath("$.items[0].id").value(event));
        action(event, "post", 0).andExpect(status().isOk());
        mvc.perform(get(february).with(user(subject))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(PATH + "?from=2025-01-03&to=2025-01-03").with(user(subject)))
                .andExpect(jsonPath("$.items[0].id").value(event));
    }

    @Test
    void historyUsesLiteralSearchAndStableNumericAndCreationOrdering() throws Exception {
        String draft = body(expense, "9").replace("Sample", "Test 50%_");
        long original = id(postEntry(key, draft).andExpect(status().isCreated()));
        long copy = id(postEntry(UUID.randomUUID(), draft).andExpect(status().isCreated()));
        assertThat(copy).isNotEqualTo(original);
        long largest = id(postEntry(UUID.randomUUID(), body(expense, "12")).andExpect(status().isCreated()));
        position(account, "-51.5", "-51.5");
        mvc.perform(get(PATH).with(user(subject)).param("search", " 50%_ "))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get(PATH).with(user(subject)).param("search", "%' OR 1=1 --"))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(PATH + "?sort=amount&type=EXPENSE").with(user(subject)))
                .andExpect(jsonPath("$.items[0].id").value(largest))
                .andExpect(jsonPath("$.items[1].id").value(copy))
                .andExpect(jsonPath("$.items[2].id").value(original));
        mvc.perform(get(PATH + "?sort=createdAt&direction=asc&type=EXPENSE&size=2&page=1").with(user(subject)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(largest));
        mvc.perform(get(PATH + "?size=100&page=1").with(user(subject)))
                .andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.totalElements").value(4));
    }

    private static final String PORTFOLIO = "/api/v1/investments";
    private static final String RATES = "/api/v1/exchange-rates";

    private ResultActions quote(String rate) throws Exception {
        return mvc.perform(put(RATES).with(user(subject)).with(csrf()).contentType("application/json").content("""
                {"source":"USD","target":"INR","date":"2025-01-01","rate":"%s"}
                """.formatted(rate)));
    }

    private long dollars() throws Exception {
        return id(createPlan("/api/v1/accounts", """
                {"name":"FX wallet","type":"BANK","currency":"USD","openingBalance":"100","openingDate":"2025-01-01"}
                """, UUID.randomUUID()).andExpect(status().isCreated()));
    }

    @Test
    void convertedTransferRetainsBothLegsAcrossCorrectionsEditsAndVoid() throws Exception {
        var usd = dollars();
        var inr = openInr("Savings", "BANK", "0");
        var transfer = movement("TRANSFER", usd, inr, "10.01");
        postEntry(key, transfer).andExpect(status().isConflict());
        quote("0").andExpect(status().isBadRequest());
        quote("-1").andExpect(status().isBadRequest());
        quote("80.123").andExpect(status().isOk());
        postEntry(key, transfer.replace("{", "{\"destinationAmount\":\"801\"," )).andExpect(status().isBadRequest());
        var event = id(postEntry(key, transfer).andExpect(status().isCreated())
                .andExpect(jsonPath("$.destinationSignedAmount").value("802.03"))
                .andExpect(jsonPath("$.destinationCurrency").value("INR")));
        quote("85").andExpect(status().isOk());
        postEntry(key, transfer).andExpect(status().isOk()).andExpect(jsonPath("$.rate").value("80.123"));
        balance(usd, "89.99");
        balance(inr, "802.03");
        mvc.perform(get(RATES).with(user(other))).andExpect(jsonPath("$.length()").value(0));
        edit(event, 0, transfer.replace("{", "{\"rate\":\"80\",\"destinationAmount\":\"800.8\","))
                .andExpect(status().isOk());
        balance(inr, "800.8");
        action(event, "void", 1).andExpect(status().isOk());
        balance(usd, "100");
        balance(inr, "0");
        verifyBackup();
    }

    private ResultActions trade(long asset, long bank, String side, String units, String price, UUID operation) throws Exception {
        return createPlan(PORTFOLIO + "/" + asset + "/trades", """
                {"accountId":%d,"side":"%s","date":"2025-01-02","quantity":"%s","unitPrice":"%s","fees":"0"}
                """.formatted(bank, side, units, price), operation);
    }

    @Test
    void tradesReconcilePositionsWithoutOrdinaryFlowsAndReplayCorrections() throws Exception {
        long bank = openInr("Funding", "BANK", "1000");
        var asset = id(createPlan(PORTFOLIO, """
                {"name":"Synthetic","type":"ETF","currency":"USD"}
                """, key).andExpect(status().isCreated()));
        var path = PORTFOLIO + "/" + asset + "/prices";
        var price = "{\"date\":\"2025-01-03\",\"price\":\"11.5\"}";
        mvc.perform(put(path).with(user(other)).with(csrf()).contentType("application/json").content(price))
                .andExpect(status().isNotFound());
        trade(asset, bank, "BUY", "0.25", "10", UUID.randomUUID()).andExpect(status().isConflict());
        quote("80").andExpect(status().isOk());
        trade(asset, bank, "BUY", "2", "10", UUID.randomUUID()).andExpect(status().isConflict());
        long first = id(trade(asset, bank, "BUY", "0.25", "10", key).andExpect(status().isCreated()));
        trade(asset, bank, "BUY", "0.25", "10", key).andExpect(status().isOk());
        trade(asset, bank, "BUY", "0.25", "14", UUID.randomUUID()).andExpect(status().isCreated());
        balance(bank, "520");
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.value").isEmpty()).andExpect(jsonPath("$.holdings[0].average").value("12"));
        trade(asset, bank, "SELL", "0.500000000001", "16", UUID.randomUUID()).andExpect(status().isConflict());
        long sale = id(trade(asset, bank, "SELL", "0.125", "16", UUID.randomUUID()).andExpect(status().isCreated()));
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json").content(price))
                .andExpect(status().isOk());
        balance(bank, "680");
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("344.8")).andExpect(jsonPath("$.realized").value("40"))
                .andExpect(jsonPath("$.holdings[0].cost").value("4.5"))
                .andExpect(jsonPath("$.holdings[0].average").value("12"))
                .andExpect(jsonPath("$.holdings[0].unrealized").value("-0.19"));
        mvc.perform(get(PORTFOLIO).with(user(other))).andExpect(jsonPath("$.holdings.length()").value(0));
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json")
                .content(price.replace("2025-01-03", "2025-01-02").replace("11.5", "20"))).andExpect(status().isOk());
        quote("90").andExpect(status().isOk());
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(jsonPath("$.value").value("387.9"))
                .andExpect(jsonPath("$.realized").value("40"))
                .andExpect(jsonPath("$.holdings[0].history[0].rate").value("80"));
        action(first, "void", 0).andExpect(status().isOk());
        balance(bank, "880");
        trade(asset, bank, "BUY", "0.25", "10", UUID.randomUUID()).andExpect(status().isCreated());
        balance(bank, "655");
        action(sale, "void", 0).andExpect(status().isOk());
        balance(bank, "495");
        trade(asset, bank, "SELL", "0.5", "13", UUID.randomUUID()).andExpect(status().isCreated());
        balance(bank, "1080");
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(jsonPath("$.cost").value("0"))
                .andExpect(jsonPath("$.value").value("0")).andExpect(jsonPath("$.holdings[0].quantity").value("0"));
        mvc.perform(get("/api/v1/reports?period=CUSTOM&from=2025-01-01&to=2025-01-31").with(user(subject)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.netCashFlow").value("0"))
                .andExpect(jsonPath("$.converted.expenses").value("0"));
        verifyBackup();
    }

    @Test
    void reportingUsesPostingSnapshotsAndCurrentPositionsIndependently() throws Exception {
        var usd = dollars();
        var range = REPORTS + "?period=CUSTOM&from=2025-01-01&to=2025-01-31";
        mvc.perform(get(range).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.converted.cash").isEmpty()).andExpect(jsonPath("$.converted.missing").isNotEmpty());
        quote("80").andExpect(status().isOk());
        var draft = body(income, "1.01").replace("\"accountId\":" + account, "\"accountId\":" + usd);
        postEntry(key, draft).andExpect(status().isCreated());
        quote("82").andExpect(status().isOk());
        mvc.perform(get(RATES).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rate").value("82")).andExpect(jsonPath("$[0].date").value("2025-01-01"));
        mvc.perform(get(range).with(user(subject))).andExpect(status().isOk())
                .andExpect(jsonPath("$.converted.cash").value("6519.82"))
                .andExpect(jsonPath("$.converted.income").value("80.8"))
                .andExpect(jsonPath("$.converted.missing.length()").value(0));
    }

    @Test
    void highPrecisionFeesAndFailedCashWriteLeaveRecoverableTradeKey() throws Exception {
        long bank = openInr("Trading cash", "BANK", "120");
        var asset = id(createPlan(PORTFOLIO, """
                {"name":"Decimal asset","type":"CRYPTOCURRENCY","currency":"INR"}
                """, key).andExpect(status().isCreated()));
        var path = PORTFOLIO + "/" + asset + "/trades";
        var buy = """
                {"accountId":%d,"side":"BUY","date":"2025-01-02","quantity":"0.000000000125",
                 "unitPrice":"800000000000","fees":"1.01"}
                """.formatted(bank);
        var operation = UUID.randomUUID();
        jdbc.execute("alter table account_effects add constraint test_trade check (signed_amount <> -101.01)");
        try {
            createPlan(path, buy, operation).andExpect(status().isConflict());
        } finally {
            jdbc.execute("alter table account_effects drop constraint test_trade");
        }
        position(bank, "120", "120");
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(jsonPath("$.holdings[0].history").isEmpty());
        long purchase = id(createPlan(path, buy, operation).andExpect(status().isCreated()));
        balance(bank, "18.99");
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(jsonPath("$.cost").value("101.01"))
                .andExpect(jsonPath("$.holdings[0].quantity").value("0.000000000125"));
        createPlan(path, buy.replace("BUY", "SELL"), UUID.randomUUID()).andExpect(status().isCreated());
        action(purchase, "void", 0).andExpect(status().isConflict());
        balance(bank, "117.98");
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(jsonPath("$.realized").value("-2.02"))
                .andExpect(jsonPath("$.cost").value("0"));
    }


    @Test
    void plannedConversionPostsExactlyTheAgreedAmountsAndRollsBackARejectedCredit() throws Exception {
        var usd = dollars();
        var savings = openInr("Foreign credit", "BANK", "0");
        var transfer = movement("TRANSFER", usd, savings, "2.5");
        var agreed = outstanding(transfer, "PENDING").replace("{", "{\"rate\":\"81.001\",\"destinationAmount\":\"202.5\",");
        long id = id(postEntry(key, agreed).andExpect(status().isCreated()));
        position(usd, "100", "97.5");
        position(savings, "0", "202.5");
        quote("90").andExpect(status().isOk());
        action(id, "post", 0).andExpect(status().isOk()).andExpect(jsonPath("$.rate").value("81.001"));
        balance(usd, "97.5");
        balance(savings, "202.5");
        jdbc.execute("alter table account_effects add constraint fx_rollback check (signed_amount <> 225)");
        try {
            edit(id, 1, transfer.replace("{", "{\"rate\":\"90\",")).andExpect(status().isInternalServerError());
        } finally {
            jdbc.execute("alter table account_effects drop constraint fx_rollback");
        }
        balance(usd, "97.5");
        balance(savings, "202.5");
        action(id, "void", 1).andExpect(status().isOk());
        balance(usd, "100");
        balance(savings, "0");
    }

    @Test
    void assetMetadataIsVersionedAndCannotRedenominateHistoryOrCrossUsers() throws Exception {
        var asset = id(createPlan(PORTFOLIO, """
                {"name":"Example asset","type":"OTHER","currency":"INR"}
                """, key).andExpect(status().isCreated()));
        var path = PORTFOLIO + "/" + asset;
        var update = """
                {"name":"Updated","symbol":"ABC","type":"BOND","currency":"INR","version":0}
                """;
        mvc.perform(put(path).with(user(other)).with(csrf()).contentType("application/json").content(update))
                .andExpect(status().isNotFound());
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json").content(update.replace("INR","USD")))
                .andExpect(status().isConflict());
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json").content(update))
                .andExpect(status().isNoContent());
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json").content(update))
                .andExpect(status().isConflict());
        mvc.perform(get(PORTFOLIO).with(user(subject))).andExpect(jsonPath("$.holdings[0].symbol").value("ABC"))
                .andExpect(jsonPath("$.holdings[0].version").value(1));
    }

    private static final String DEBTS = "/api/v1/debts";

    private String debt(long bank, String type, String principal) {
        return """
                {"details":{"title":"Example","dueDate":"2025-01-15"},"type":"%s","currency":"INR",
                 "payment":{"accountId":%d,"date":"2025-01-02","principal":"%s","interest":"0"}}
                """.formatted(type, bank, principal);
    }

    private String payment(long bank, String principal, String interest, Long category) {
        return """
                {"accountId":%d,"date":"2025-01-03","principal":"%s","interest":"%s","categoryId":%s}
                """.formatted(bank, principal, interest, category);
    }

    private ResultActions debtList() throws Exception {
        return mvc.perform(get(DEBTS).with(user(subject))).andExpect(status().isOk());
    }

    @Test
    void borrowedPrincipalAndInterestReconcileThroughBudgetSettlementAndVoid() throws Exception {
        var bank = openInr("Debt bank", "BANK", "1000");
        quote("80").andExpect(status().isOk());
        createPlan(BUDGETS, """
                {"month":"2025-01","amount":"10","categoryId":%d}
                """.formatted(expense), UUID.randomUUID()).andExpect(status().isCreated());
        january().andExpect(jsonPath("$.converted.netWorth").value("-720"));
        String draft = debt(bank, "BORROWED", "500");
        long loan = id(createPlan(DEBTS, draft, key).andExpect(status().isCreated()));
        createPlan(DEBTS, draft, key).andExpect(status().isOk());
        balance(bank, "1500");
        january().andExpect(jsonPath("$.converted.liabilities").value("2220"))
                .andExpect(jsonPath("$.converted.netWorth").value("-720"))
                .andExpect(jsonPath("$.income").value("0"));
        var path = DEBTS + "/" + loan + "/settlements";
        var origin = jdbc.queryForObject("select id from transaction_events where debt_id=?", Long.class, loan);
        var operation = UUID.randomUUID();
        var partial = payment(bank, "200", "0", null);
        createPlan(path, partial, operation).andExpect(status().isCreated());
        createPlan(path, partial, operation).andExpect(status().isOk());
        createPlan(path, payment(bank, "201", "0", null), operation).andExpect(status().isConflict());
        action(origin, "void", 0).andExpect(status().isConflict());
        balance(bank, "1300");
        january().andExpect(jsonPath("$.converted.borrowed").value("300"))
                .andExpect(jsonPath("$.converted.netWorth").value("-720"));
        debtList().andExpect(jsonPath("$.items[0].progress").value("40")).andExpect(jsonPath("$.items[0].status").value("OVERDUE"));
        var full = payment(bank, "300", "5.25", expense);
        createPlan(path, payment(bank, "301", "0", null), UUID.randomUUID()).andExpect(status().isConflict());
        createPlan(path, payment(bank, "0", "0", null), UUID.randomUUID()).andExpect(status().isBadRequest());
        createPlan(path, payment(bank, "-1", "0", null), UUID.randomUUID()).andExpect(status().isBadRequest());
        createPlan(path, payment(bank, "300", "5", income), UUID.randomUUID()).andExpect(status().isConflict());
        mvc.perform(post(path).with(user(other)).with(csrf()).contentType("application/json")
                .header("Idempotency-Key", UUID.randomUUID()).content(full)).andExpect(status().isNotFound());
        mvc.perform(get(DEBTS).with(user(other))).andExpect(jsonPath("$.items.length()").value(0));
        var result = createPlan(path, full, UUID.randomUUID()).andExpect(status().isCreated());
        var posting = json.readTree(result.andReturn().getResponse().getContentAsString()).get("transactionId").asLong();
        debtList().andExpect(jsonPath("$.items[0].status").value("SETTLED")).andExpect(jsonPath("$.items[0].interest").value("5.25"));
        january().andExpect(jsonPath("$.converted.interestPaid").value("5.25"))
                .andExpect(jsonPath("$.converted.netWorth").value("-725.25"))
                .andExpect(jsonPath("$.netExpenses").value("5.25"));
        budgets("2025-01").andExpect(jsonPath("$.items[0].utilized").value("5.25"));
        report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.netCashFlow").value("-5.25"));
        action(posting, "void", 0).andExpect(status().isOk());
        balance(bank, "1300");
        debtList().andExpect(jsonPath("$.items[0].outstanding").value("300")).andExpect(jsonPath("$.items[0].interest").value("0"));
        budgets("2025-01").andExpect(jsonPath("$.items[0].utilized").value("0"));
        createPlan(path, payment(bank, "0", "2", expense), UUID.randomUUID()).andExpect(status().isCreated());
        january().andExpect(jsonPath("$.converted.netWorth").value("-722")).andExpect(jsonPath("$.liabilities").value("300"));
        verifyBackup();
    }

    @Test
    void lendingAndCollectionsPreservePrincipalAndRecognizeOnlyInterest() throws Exception {
        var bank = openInr("Loan bank", "BANK", "100");
        createPlan(DEBTS, debt(bank, "LENT", "101"), key).andExpect(status().isConflict());
        debtList().andExpect(jsonPath("$.items.length()").value(0));
        var loan = id(createPlan(DEBTS, debt(bank, "LENT", "100").replace(",\"dueDate\":\"2025-01-15\"", ""), key)
                .andExpect(status().isCreated()));
        balance(bank, "0");
        debtList().andExpect(jsonPath("$.items[0].status").value("ACTIVE"));
        january().andExpect(jsonPath("$.netWorth").value("100")).andExpect(jsonPath("$.netExpenses").value("0"));
        var path = DEBTS + "/" + loan + "/settlements";
        createPlan(path, payment(bank, "0", "2", income), UUID.randomUUID()).andExpect(status().isCreated());
        debtList().andExpect(jsonPath("$.items[0].outstanding").value("100"));
        january().andExpect(jsonPath("$.netWorth").value("102"));
        createPlan(path, payment(bank, "100", "1", income), UUID.randomUUID()).andExpect(status().isCreated());
        balance(bank, "103");
        january().andExpect(jsonPath("$.netWorth").value("103")).andExpect(jsonPath("$.income").value("3"))
                .andExpect(jsonPath("$.converted.interestReceived").value("3"));
        createPlan(path, payment(bank, "1", "0", null), UUID.randomUUID()).andExpect(status().isConflict());
    }

    @Test
    void debtFxPreservesExecutedCashAndReportsInterestAtPostingRate() throws Exception {
        var bank = openInr("Cross currency", "BANK", "2000");
        var draft = debt(bank, "BORROWED", "10").replace("INR", "USD");
        createPlan(DEBTS, draft, key).andExpect(status().isConflict());
        quote("80").andExpect(status().isOk());
        var loan = id(createPlan(DEBTS, draft, key).andExpect(status().isCreated()));
        balance(bank, "2800");
        var path = DEBTS + "/" + loan + "/settlements";
        createPlan(path, payment(bank, "4", "0.5", expense), UUID.randomUUID()).andExpect(status().isCreated());
        quote("85").andExpect(status().isOk());
        balance(bank, "2440");
        debtList().andExpect(jsonPath("$.items[0].history[0].rate").value("80"))
                .andExpect(jsonPath("$.items[0].outstanding").value("6"));
        january().andExpect(jsonPath("$.converted.borrowed").value("510"))
                .andExpect(jsonPath("$.converted.interestPaid").value("40"))
                .andExpect(jsonPath("$.converted.netWorth").value("102.5"));
        verifyBackup();
    }

    @Test
    void investmentsAndAccountLiabilitiesReconcileAtCurrentPricesExactlyOnce() throws Exception {
        var bank = openInr("Investing", "BANK", "1000");
        var holding = id(createPlan(PORTFOLIO, """
                {"name":"Synthetic fund","type":"ETF","currency":"INR"}
                """, key).andExpect(status().isCreated()));
        january().andExpect(jsonPath("$.converted.netWorth").isEmpty())
                .andExpect(jsonPath("$.converted.missing").isNotEmpty());
        quote("80").andExpect(status().isOk());
        january().andExpect(jsonPath("$.converted.netWorth").value("-720"));
        trade(holding, bank, "BUY", "2", "125", UUID.randomUUID()).andExpect(status().isCreated());
        balance(bank, "750");
        january().andExpect(jsonPath("$.netWorth").isEmpty()).andExpect(jsonPath("$.converted.netWorth").isEmpty())
                .andExpect(jsonPath("$.converted.missing").isNotEmpty());
        var price = PORTFOLIO + "/" + holding + "/prices";
        for (var value : List.of("125", "150")) {
            mvc.perform(put(price).with(user(subject)).with(csrf()).contentType("application/json")
                    .content("{\"date\":\"2025-01-03\",\"price\":\"" + value + "\"}")).andExpect(status().isOk());
            balance(bank, "750");
            var worth = value.equals("125") ? "-720" : "-670";
            january().andExpect(jsonPath("$.converted.netWorth").value(worth))
                    .andExpect(jsonPath("$.converted.liabilities").value("1720"))
                    .andExpect(jsonPath("$.netExpenses").value("0")).andExpect(jsonPath("$.income").value("0"));
            report("2025-01-01", "2025-01-31").andExpect(jsonPath("$.converted.netWorth").value(worth));
        }
        january().andExpect(jsonPath("$.converted.unrealized").value("50"))
                .andExpect(jsonPath("$.assets").value("1050"));
        var otherBank = openInr("Transfer", "BANK", "0");
        postEntry(UUID.randomUUID(), movement("TRANSFER", bank, otherBank, "200")).andExpect(status().isCreated());
        january().andExpect(jsonPath("$.converted.netWorth").value("-670"));
        verifyBackup();
    }

    @Test
    void debtMetadataIsVersionedAndFailedAndForeignPostingsLeaveNoCashOrPrincipal() throws Exception {
        var bank = openInr("Wallet", "BANK", "500");
        var request = debt(bank, "BORROWED", "333.33");
        var loan = id(createPlan(DEBTS, request, key).andExpect(status().isCreated()));
        var path = DEBTS + "/" + loan;
        var edit = """
                {"title":"Revised","dueDate":null,"counterparty":"Example","version":0}
                """;
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json").content(edit))
                .andExpect(status().isNoContent());
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json").content(edit))
                .andExpect(status().isConflict());
        mvc.perform(put(path).with(user(subject)).with(csrf()).contentType("application/json")
                .content(edit.replace("{", "{\"principal\":\"3\","))).andExpect(status().isBadRequest());
        var settlement = path + "/settlements";
        var op = UUID.randomUUID();
        var body = payment(bank, "100", "1.11", expense);
        jdbc.execute("alter table account_effects add constraint fail_debt check (signed_amount <> -101.11)");
        try {
            createPlan(settlement, body, op).andExpect(status().isConflict());
        } finally {
            jdbc.execute("alter table account_effects drop constraint fail_debt");
        }
        balance(bank, "833.33");
        debtList().andExpect(jsonPath("$.items[0].title").value("Revised"))
                .andExpect(jsonPath("$.items[0].history.length()").value(1))
                .andExpect(jsonPath("$.totals[0].borrowed").value("333.33"));
        createPlan(settlement, body, op).andExpect(status().isCreated());
        balance(bank, "732.22");
        var origin = jdbc.queryForObject("select id from transaction_events where debt_id=? and kind='BORROW'", Long.class, loan);
        var paymentId = jdbc.queryForObject("select id from transaction_events where debt_id=? and kind='REPAY'", Long.class, loan);
        action(paymentId, "void", 0).andExpect(status().isOk());
        action(origin, "void", 0).andExpect(status().isOk());
        balance(bank, "500");
        debtList().andExpect(jsonPath("$.items.length()").value(0));
        createPlan(DEBTS, debt(account, "BORROWED", "500"), UUID.randomUUID()).andExpect(status().isConflict());
    }

    @Test
    void simultaneousFinalPaymentsCanOnlySettleTheSamePrincipalOnce() throws Exception {
        var bank = openInr("Concurrency", "BANK", "1000");
        var loan = id(createPlan(DEBTS, debt(bank, "BORROWED", "125"), key).andExpect(status().isCreated()));
        var path = DEBTS + "/" + loan + "/settlements";
        var start = new CountDownLatch(2);
        Callable<Integer> settle = () -> {
            start.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out at start gate");
            return createPlan(path, payment(bank, "125", "0", null), UUID.randomUUID())
                    .andReturn().getResponse().getStatus();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var calls = pool.invokeAll(List.of(settle, settle), 15, TimeUnit.SECONDS);
            assertThat(List.of(calls.getFirst().get(), calls.getLast().get())).containsExactlyInAnyOrder(201, 409);
        }
        balance(bank, "1000");
        debtList().andExpect(jsonPath("$.items[0].history.length()").value(2))
                .andExpect(jsonPath("$.totals[0].borrowed").value("0"));
    }

    @Test
    void foreignDebtRequiresCurrentCoverageEvenWhenExecutionRateIsKnown() throws Exception {
        var bank = openInr("Converted proceeds", "BANK", "100");
        var draft = debt(bank, "BORROWED", "2").replace("INR", "EUR")
                .replace("\"interest\":\"0\"", "\"interest\":\"0\",\"rate\":\"85.55\"");
        createPlan(DEBTS, draft, key).andExpect(status().isCreated());
        balance(bank, "271.1");
        quote("80").andExpect(status().isOk());
        january().andExpect(jsonPath("$.converted.netWorth").isEmpty())
                .andExpect(jsonPath("$.converted.liabilities").isEmpty())
                .andExpect(jsonPath("$.converted.borrowed").isEmpty())
                .andExpect(jsonPath("$.converted.assets").value("271.1"))
                .andExpect(jsonPath("$.converted.missing.length()").value(1));
    }
}
