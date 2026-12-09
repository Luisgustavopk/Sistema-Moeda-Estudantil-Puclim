package br.pucminas.puclim.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        var saved = owner.client().ok("PUT", path, firstConfiguration);
        var savedAdditions = saved.path("additionalBenefits");
        assertFalse(savedAdditions.get(0).has("discountCoins"));
        assertFalse(savedAdditions.get(1).has("gift"));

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
        student.result(student.call("POST", "/vantagens/" + advantage.id() + "/resgates", Map.of(), key), 409);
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
    void cashbackKeysDifferingOnlyByCaseProduceSeparatePromises() throws Exception {
        var fixture = data.academic();
        var owner = data.partner("EMPRESA");
        var advantage = data.advantage(owner, 20);
        data.transfer(fixture, 100, "Cashback com duas chaves");
        String path = "/vantagens/" + advantage.id();

        owner.client().expect("PUT", path, configured(advantage,
                List.of(cashback("A", 0, 5), cashback("A", 1, 10))), 400);
        owner.client().ok("PUT", path, configured(advantage,
                List.of(cashback("A", 0, 5), cashback("a", 1, 10))));

        var issued = redeemWithPreview(fixture.student().client(), advantage);
        assertGrantOrder(issued, "A", "a");
        assertEquals(Map.of("A", 5L, "a", 10L), jdbc.query(
                "select additional_key, amount from cashback_promises where coupon_id = ?",
                rows -> {
                    Map<String, Long> amounts = new HashMap<>();
                    while (rows.next())
                        amounts.put(rows.getString("additional_key"), rows.getLong("amount"));
                    return amounts;
                }, issued.path("id").asString()));
    }

    @Test
    void maximumGiftConfigurationSurvivesIssuanceAndCouponLookup() throws Exception {
        var fixture = data.academic();
        var owner = data.partner("EMPRESA");
        var advantage = data.advantage(owner, 20);
        data.transfer(fixture, 100, "Resgate com vinte brindes");
        String description = "Vale café: " + "\"\\".repeat(93) + "fim";
        List<Map<String, Object>> additions = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (int position = 0; position < 20; position++) {
            String key = "brinde-" + "a".repeat(71) + "%02d".formatted(position);
            keys.add(key);
            additions.add(Map.of("key", key, "type", "BRINDE", "position", position, "gift", description));
        }
        owner.client().ok("PUT", "/vantagens/" + advantage.id(), configured(advantage, additions));

        var issued = redeemWithPreview(fixture.student().client(), advantage);
        var stored = owner.client().ok("GET", "/cupons/" + issued.path("code").asString(), null);
        assertGrantOrder(stored, keys.toArray(String[]::new));
        for (var grant : stored.path("benefit").path("additionalBenefits"))
            assertEquals(description, grant.path("description").asString());
    }

    @Test
    void editingCostOrPolicyRevalidatesStoredAdditionsWhenListIsOmitted() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var owner = data.partner("EMPRESA");
        var advantage = data.advantage(owner, 100);
        String path = "/vantagens/" + advantage.id();
        String previewPath = path + "/resgates/previa";
        owner.client().ok("PUT", path, configured(advantage, List.of(discount("extra", 0))));
        var original = student.ok("GET", previewPath, null).path("benefit");

        var edit = new HashMap<>(advantage.input());
        edit.put("cost", 10);
        owner.client().expect("PUT", path, edit, 400);
        edit.put("cost", 100);
        edit.put("benefitPolicy", Map.of("type", "DESCONTO_MOEDAS", "discountCoins", 90));
        owner.client().expect("PUT", path, edit, 400);
        assertEquals(original, student.ok("GET", previewPath, null).path("benefit"));

        edit.put("benefitPolicy", Map.of("type", "DESCONTO_MOEDAS", "discountCoins", 20));
        owner.client().ok("PUT", path, edit);
        var updated = student.ok("GET", previewPath, null).path("benefit");
        assertEquals(70, updated.path("cost").asLong());
        assertEquals("extra", updated.path("additionalBenefits").get(0).path("key").asString());
    }

    @Test
    void invalidPreviouslySavedDiscountCannotBeQuotedOrDebited() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var owner = data.partner("EMPRESA");
        var advantage = data.advantage(owner, 20);
        String path = "/vantagens/" + advantage.id();
        data.transfer(fixture, 100, "Saldo para testar configuração antiga");
        owner.client().ok("PUT", path, configured(advantage, List.of(discount("extra", 0))));
        jdbc.update("update advantages set cost=? where id=?", 10, advantage.id());

        student.expect("GET", path + "/resgates/previa", null, 409);
        student.result(student.call("POST", path + "/resgates", null, UUID.randomUUID().toString()), 409);
        assertEquals(100, balance(fixture.student().id()));
        assertEquals(0, student.ok("GET", "/cupons", null).path("total").asInt());

        owner.client().ok("PUT", path, configured(advantage, List.of()));
        assertEquals(20, data.redeem(fixture.student(), advantage).path("cost").asLong());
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

        var donated = redeemWithPreview(student, advantage);
        student.ok("POST", "/gamificacao/cupons/" + donated.path("code").asString() + "/doar",
                Map.of("beneficiaryId", beneficiary.id()));
        assertEquals("INVALIDADO", promiseStatus(donated.path("id").asString()));

        var canceled = redeemWithPreview(student, advantage);
        student.ok("POST", "/cupons/" + canceled.path("code").asString() + "/cancelar", null);
        assertEquals("INVALIDADO", promiseStatus(canceled.path("id").asString()));

        var expired = redeemWithPreview(student, advantage);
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

    private JsonNode redeemWithPreview(br.pucminas.puclim.support.ApiTestClient student, TestAdvantage advantage)
            throws Exception {
        String path = "/vantagens/" + advantage.id();
        var preview = student.ok("GET", path + "/resgates/previa", null);
        return redeem(student, path, preview, UUID.randomUUID().toString());
    }

    private JsonNode redeem(br.pucminas.puclim.support.ApiTestClient student, String path, JsonNode preview,
            String key) throws Exception {
        return student.result(student.call("POST", path + "/resgates", Map.of("quote", quote(preview)), key), 200);
    }

    private Map<String, Object> quote(JsonNode preview) {
        var benefit = preview.path("benefit");
        return Map.of("version", benefit.path("version").asInt(), "cost", benefit.path("cost").asLong());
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
