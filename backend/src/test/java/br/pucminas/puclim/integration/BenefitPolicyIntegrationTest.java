package br.pucminas.puclim.integration;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import br.pucminas.puclim.repository.GamificationRepository;
import br.pucminas.puclim.support.AbstractDatabaseTest;
import br.pucminas.puclim.support.TestDataFactory.TestAdvantage;
import tools.jackson.databind.JsonNode;

@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:(mysql|mariadb):.*")
class BenefitPolicyIntegrationTest extends AbstractDatabaseTest {
    @Autowired
    GamificationRepository gamification;

    @Test
    void meritControlsEligibilityAndCouponKeepsItsGrantedTermsOnReplayAndHistory() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var owner = data.partner("EMPRESA");
        var company = owner.client();
        var advantage = data.advantage(owner, 100);
        String offer = "/vantagens/" + advantage.id();
        String redeem = offer + "/resgates";
        String previewPath = redeem + "/previa";
        String key = UUID.randomUUID().toString();
        var policy = Map.of("type", "MERITO", "minimumMerit", 80, "discountCoins", 20);
        var request = withPolicy(advantage, policy);
        data.partner("EMPRESA").client().expect("PUT", offer, request, 403);
        company.ok("PUT", offer, request);
        assertEquals("MERITO", company.ok("PUT", offer, advantage.input()).path("benefitPolicy").path("type").asString());

        data.transfer(fixture, 79, "Reconhecimento");
        assertFalse(student.ok("GET", previewPath, null).path("eligible").asBoolean());
        student.result(student.call("POST", redeem, Map.of(), key), 409);
        data.transfer(fixture, 1, "Reconhecimento");
        var preview = student.ok("GET", previewPath, null);
        assertTrue(preview.path("eligible").asBoolean());
        assertEquals(80, preview.path("benefit").path("cost").asLong());
        var coupon = student.result(student.call("POST", redeem, quote(preview), key), 200);
        assertEquals(80, coupon.path("cost").asLong());
        assertEquals(0, student.ok("GET", previewPath, null).path("balance").asLong());
        assertEquals(80, gamification.totalEligibleReceived(fixture.student().id()));

        company.ok("PUT", offer, withPolicy(advantage, Map.of("type", "CUSTO_FIXO")));
        var replay = student.result(student.call("POST", redeem, quote(preview), key), 200);
        assertEquals(coupon.path("id"), replay.path("id"));
        assertEquals(coupon.path("code"), replay.path("code"));
        assertEquals(coupon.path("benefit"), replay.path("benefit"));
        var history = student.ok("GET", "/cupons", null).path("items");
        assertEquals(1, history.size());
        assertEquals(coupon.path("benefit"), history.get(0).path("benefit"));
        assertEquals(coupon.path("benefit"), company.ok("GET", "/cupons/" + coupon.path("code").asString(), null).path("benefit"));
    }

    @Test
    void changingGiftInvalidatesTheQuoteEvenWhenCostIsTheSame() throws Exception {
        var fixture = data.academic();
        data.transfer(fixture, 100, "Reconhecimento");
        var student = fixture.student().client();
        var company = data.partner("EMPRESA");
        var advantage = data.advantage(company, 25);
        String offer = "/vantagens/" + advantage.id();
        String redeem = offer + "/resgates";
        String key = UUID.randomUUID().toString();
        company.client().ok("PUT", offer, withPolicy(advantage, Map.of("type", "BRINDE", "gift", " Café ")));
        var oldPreview = student.ok("GET", redeem + "/previa", null);
        assertEquals("Café", oldPreview.path("benefit").path("gift").asString());
        company.client().ok("PUT", offer, withPolicy(advantage, Map.of("type", "BRINDE", "gift", "Chá")));
        student.result(student.call("POST", redeem, quote(oldPreview), key), 409);
        assertEquals(0, student.ok("GET", "/cupons", null).path("items").size());
        var preview = student.ok("GET", redeem + "/previa", null);
        assertEquals(100, preview.path("balance").asLong());
        var coupon = student.result(student.call("POST", redeem, quote(preview), key), 200);
        assertEquals(25, coupon.path("cost").asLong());
        assertEquals("Chá", coupon.path("benefit").path("gift").asString());
        assertEquals(coupon.path("id"), student.result(student.call("POST", redeem, quote(preview), key), 200).path("id"));
        assertEquals(75, student.ok("GET", redeem + "/previa", null).path("balance").asLong());
    }

    @Test
    void progressivePolicyUsesTheHighestReachedTierAndPercentageKeepsCoinCost() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var company = data.partner("EMPRESA");
        var advantage = data.advantage(company, 100);
        String offer = "/vantagens/" + advantage.id();
        String preview = offer + "/resgates/previa";
        assertEquals("CUSTO_FIXO", student.ok("GET", preview, null).path("benefit").path("type").asString());
        company.client().ok("PUT", offer, withPolicy(advantage, Map.of("type", "PROGRESSIVA", "tiers", List.of(
                Map.of("minimumMerit", 50, "discountCoins", 10), Map.of("minimumMerit", 100, "discountCoins", 30)))));
        assertEquals(100, student.ok("GET", preview, null).path("benefit").path("cost").asLong());
        data.transfer(fixture, 50, "Reconhecimento");
        assertEquals(90, student.ok("GET", preview, null).path("benefit").path("cost").asLong());
        data.transfer(fixture, 50, "Reconhecimento");
        assertEquals(70, student.ok("GET", preview, null).path("benefit").path("cost").asLong());

        company.client().expect("PUT", offer, withPolicy(advantage,
                Map.of("type", "DESCONTO_MOEDAS", "discountCoins", 100)), 400);
        company.client().expect("PUT", offer, withPolicy(advantage,
                Map.of("type", "DESCONTO_MOEDAS", "discountCoins", 2.5)), 400);
        company.client().ok("PUT", offer, withPolicy(advantage,
                Map.of("type", "DESCONTO_MOEDAS", "discountCoins", 15)));
        assertEquals(85, student.ok("GET", preview, null).path("benefit").path("cost").asLong());
        company.client().ok("PUT", offer, withPolicy(advantage,
                Map.of("type", "DESCONTO_PERCENTUAL", "percentage", 50, "referencePrice", 10.01)));
        var benefit = student.ok("GET", preview, null).path("benefit");
        assertEquals(100, benefit.path("cost").asLong());
        assertEquals(0, new BigDecimal("5.01").compareTo(benefit.path("monetaryDiscount").decimalValue()));
    }

    private Map<String, Object> withPolicy(TestAdvantage advantage, Map<String, ?> policy) {
        var request = new HashMap<>(advantage.input());
        request.put("benefitPolicy", policy);
        return request;
    }

    private Map<String, Object> quote(JsonNode preview) {
        var benefit = preview.path("benefit");
        return Map.of("quote", Map.of("version", benefit.path("version").asInt(), "cost", benefit.path("cost").asLong()));
    }
}
