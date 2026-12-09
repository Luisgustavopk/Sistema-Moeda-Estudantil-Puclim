package br.pucminas.puclim.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import br.pucminas.puclim.config.GamificationJobs;
import br.pucminas.puclim.support.AbstractDatabaseTest;
import br.pucminas.puclim.support.TestDataFactory.TestAdvantage;
import tools.jackson.databind.JsonNode;

@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:(mysql|mariadb):.*")
class BenefitDecoratorIntegrationTest extends AbstractDatabaseTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired GamificationJobs jobs;

    @Test
    void strategyAndOrderedDecoratorsAreQuotedDebitedAndSnapshottedPerCoupon() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var owner = data.partner("EMPRESA");
        var company = owner.client();
        var advantage = data.advantage(owner, 100);
        String path = "/vantagens/" + advantage.id();
        data.transfer(fixture, 300, "Resgate com adicionais");
        var firstOrder = List.of(gift("gift-1", 0), discount("discount-1", 1));
        var firstConfiguration = new HashMap<>(configured(advantage, firstOrder));
        firstConfiguration.put("benefitPolicy", Map.of("type", "DESCONTO_MOEDAS", "discountCoins", 20));
        owner.client().ok("PUT", path, firstConfiguration);

        var preview = student.ok("GET", path + "/resgates/previa", null);
        assertEquals(70, preview.path("benefit").path("cost").asLong());
        var first = redeem(student, path, preview, UUID.randomUUID().toString());
        assertEquals(70, first.path("cost").asLong());
        assertGrantOrder(first, "gift-1", "discount-1");

        var reordered = List.of(discount("discount-1", 0), gift("gift-1", 1));
        owner.client().ok("PUT", path, configured(advantage, reordered));
        student.result(student.call("POST", path + "/resgates",
                Map.of("quote", quote(preview)), UUID.randomUUID().toString()), 409);
        var secondPreview = student.ok("GET", path + "/resgates/previa", null);
        assertEquals(70, secondPreview.path("benefit").path("cost").asLong());
        var second = redeem(student, path, secondPreview, UUID.randomUUID().toString());
        assertGrantOrder(second, "discount-1", "gift-1");
        assertGrantOrder(first, "gift-1", "discount-1");

        owner.client().ok("PUT", path, configured(advantage, List.of()));
        var thirdPreview = student.ok("GET", path + "/resgates/previa", null);
        assertEquals(80, thirdPreview.path("benefit").path("cost").asLong());
        var third = redeem(student, path, thirdPreview, UUID.randomUUID().toString());
        assertEquals(80, third.path("cost").asLong());
        assertEquals(0, third.path("benefit").path("additionalBenefits").size());

        var debits = student.ok("GET", "/conta/extrato?kind=RESGATE", null);
        assertEquals(3, debits.path("total").asLong());
        assertEquals(List.of(-80L, -70L, -70L), amounts(debits.path("items")));
        var history = student.ok("GET", "/cupons", null).path("items");
        assertGrantOrder(findCoupon(history, first.path("id").asString()), "gift-1", "discount-1");
        assertGrantOrder(findCoupon(history, second.path("id").asString()), "discount-1", "gift-1");
        assertGrantOrder(company.ok("GET", "/cupons/" + first.path("code").asString(), null),
                "gift-1", "discount-1");
    }

    @Test
    void cashbackPromiseIsIdempotentAndUseDoesNotPayWithoutAuthorizedFunding() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var owner = data.partner("EMPRESA");
        var advantage = data.advantage(owner, 20);
        data.transfer(fixture, 100, "Cashback");
        owner.client().ok("PUT", "/vantagens/" + advantage.id(),
                configured(advantage, List.of(cashback("cashback-1", 0, 15))));
        String key = UUID.randomUUID().toString();
        var preview = student.ok("GET", "/vantagens/" + advantage.id() + "/resgates/previa", null);
        var issued = redeem(student, "/vantagens/" + advantage.id(), preview, key);
        var replay = redeem(student, "/vantagens/" + advantage.id(), preview, key);
        assertEquals(issued.path("id"), replay.path("id"));
        assertEquals(1, countPromises(issued.path("id").asString()));
        assertEquals("PENDENTE", promiseStatus(issued.path("id").asString()));

        String couponPath = "/cupons/" + issued.path("code").asString();
        owner.client().ok("GET", couponPath, null);
        assertEquals("PENDENTE", promiseStatus(issued.path("id").asString()));
        assertEquals(0, countConfirmed(issued.path("id").asString()));
        owner.client().ok("POST", couponPath + "/utilizar", null);
        assertEquals("PENDENTE", promiseStatus(issued.path("id").asString()));
        assertNotNull(jdbc.queryForObject(
                "select confirmed_at from cashback_promises where coupon_id=?", java.sql.Timestamp.class,
                issued.path("id").asString()));
        assertEquals(1, student.ok("GET", "/conta/extrato?kind=RESGATE", null).path("total").asLong());
        assertEquals(80, balance(fixture.student().id()));
    }

    @Test
    void donationCancellationAndExpirationInvalidateEveryPendingPromise() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var owner = data.partner("EMPRESA");
        var beneficiary = data.partner("BENEFICIARIA");
        var advantage = data.advantage(owner, 10);
        data.transfer(fixture, 100, "Cashback lifecycle");
        owner.client().ok("PUT", "/vantagens/" + advantage.id(),
                configured(advantage, List.of(cashback("cashback-1", 0, 5))));

        var donated = data.redeem(fixture.student(), advantage);
        student.ok("POST", "/gamificacao/cupons/" + donated.path("code").asString() + "/doar",
                Map.of("beneficiaryId", beneficiary.id()));
        assertEquals("INVALIDADO", promiseStatus(donated.path("id").asString()));

        var canceled = data.redeem(fixture.student(), advantage);
        student.ok("POST", "/cupons/" + canceled.path("code").asString() + "/cancelar", null);
        assertEquals("INVALIDADO", promiseStatus(canceled.path("id").asString()));

        var expired = data.redeem(fixture.student(), advantage);
        jdbc.update("update coupons set expires_at=UTC_TIMESTAMP(6)-interval 1 second where id=?",
                expired.path("id").asString());
        jobs.run();
        assertEquals("EXPIRADO", jdbc.queryForObject("select status from coupons where id=?", String.class,
                expired.path("id").asString()));
        assertEquals("INVALIDADO", promiseStatus(expired.path("id").asString()));
    }

    private Map<String, Object> configured(TestAdvantage advantage, List<Map<String, Object>> additions) {
        var input = new HashMap<>(advantage.input());
        input.put("additionalBenefits", additions);
        return input;
    }

    private Map<String, Object> gift(String key, int position) {
        return Map.of("key", key, "type", "BRINDE", "position", position, "gift", "Café");
    }

    private Map<String, Object> discount(String key, int position) {
        return Map.of("key", key, "type", "DESCONTO_EXTRA", "position", position, "discountCoins", 10);
    }

    private Map<String, Object> cashback(String key, int position, long amount) {
        return Map.of("key", key, "type", "CASHBACK", "position", position, "cashbackCoins", amount);
    }

    private JsonNode redeem(br.pucminas.puclim.support.ApiTestClient student, String path, JsonNode preview,
            String key) throws Exception {
        return student.result(student.call("POST", path + "/resgates", Map.of("quote", quote(preview)), key), 200);
    }

    private Map<String, Object> quote(JsonNode preview) {
        var benefit = preview.path("benefit");
        return Map.of("quote", Map.of("version", benefit.path("version").asInt(),
                "cost", benefit.path("cost").asLong()));
    }

    private void assertGrantOrder(JsonNode coupon, String... keys) {
        JsonNode grants = coupon.path("benefit").path("additionalBenefits");
        assertEquals(keys.length, grants.size());
        for (int i = 0; i < keys.length; i++) {
            assertEquals(keys[i], grants.get(i).path("key").asString());
            assertEquals(i, grants.get(i).path("position").asInt());
        }
    }

    private JsonNode findCoupon(JsonNode coupons, String id) {
        for (JsonNode coupon : coupons) {
            if (coupon.path("id").asString().equals(id))
                return coupon;
        }
        throw new AssertionError("Cupom ausente no histórico");
    }

    private List<Long> amounts(JsonNode items) {
        List<Long> values = new ArrayList<>();
        for (JsonNode item : items)
            values.add(item.path("amount").asLong());
        return values;
    }

    private int countPromises(String couponId) {
        return jdbc.queryForObject("select count(*) from cashback_promises where coupon_id=?", Integer.class, couponId);
    }

    private String promiseStatus(String couponId) {
        return jdbc.queryForObject("select status from cashback_promises where coupon_id=?", String.class, couponId);
    }

    private int countConfirmed(String couponId) {
        return jdbc.queryForObject("select count(*) from cashback_promises where coupon_id=? and confirmed_at is not null",
                Integer.class, couponId);
    }

    private long balance(String accountId) {
        return jdbc.queryForObject("select balance from accounts where id=?", Long.class, accountId);
    }
}
