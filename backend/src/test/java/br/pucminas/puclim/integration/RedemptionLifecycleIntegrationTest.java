package br.pucminas.puclim.integration;

import static br.pucminas.puclim.benefit.BenefitPolicyConfig.MAX_COINS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import br.pucminas.puclim.config.GamificationJobs;
import br.pucminas.puclim.repository.GamificationRepository;
import br.pucminas.puclim.support.AbstractDatabaseTest;
import br.pucminas.puclim.support.ConcurrentTestActions;

@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:(mysql|mariadb):.*")
@TestPropertySource(properties = "puclim.gamification.job-delay-ms=3600000")
@Import(RedemptionLifecycleIntegrationTest.TestClock.class)
class RedemptionLifecycleIntegrationTest extends AbstractDatabaseTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired GamificationJobs jobs;
    @Autowired GamificationRepository gamification;

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        Clock redemptionClock() {
            return Clock.fixed(Instant.now().plus(1, ChronoUnit.DAYS), ZoneId.of("America/Sao_Paulo"));
        }
    }

    @Test
    void cancellationRefundsTheOriginalEffectiveCostOnceAndKeepsTheIssuedDeadline() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var owner = data.partner("EMPRESA");
        var advantage = data.advantage(owner, 100);
        String offer = "/vantagens/" + advantage.id();
        var input = new HashMap<>(advantage.input());
        input.put("validitySeconds", 3600);
        input.put("benefitPolicy", Map.of("type", "DESCONTO_MOEDAS", "discountCoins", 20));
        owner.client().ok("PUT", offer, input);
        data.transfer(fixture, 100, "Reconhecimento");
        var coupon = data.redeem(fixture.student(), advantage);
        assertTrue(coupon.path("lifecycleManaged").asBoolean());
        assertEquals(Instant.parse(coupon.path("date").asString()).plusSeconds(3600),
                Instant.parse(coupon.path("expiresAt").asString()));
        String path = "/cupons/" + coupon.path("code").asString();
        var otherStudent = data.student(fixture.institution());
        otherStudent.client().expect("POST", path + "/cancelar", null, 403);
        owner.client().expect("POST", path + "/cancelar", null, 403);
        owner.client().ok("PUT", offer, advantage.input());

        var secondSession = data.authenticated(fixture.student());
        var results = ConcurrentTestActions.together(
                () -> student.ok("POST", path + "/cancelar", null),
                () -> secondSession.ok("POST", path + "/cancelar", null));
        assertEquals(results.getFirst(), results.getLast());
        var canceled = results.getFirst();
        assertEquals("CANCELADO", canceled.path("status").asString());
        assertEquals(coupon.path("expiresAt"), canceled.path("expiresAt"));
        assertEquals(80, canceled.path("cost").asLong());
        var refund = student.ok("GET", "/conta/extrato?kind=ESTORNO_RESGATE", null);
        assertEquals(1, refund.path("total").asInt());
        assertEquals(80, refund.path("items").get(0).path("amount").asLong());
        assertEquals(100, gamification.totalEligibleReceived(fixture.student().id()));
        assertEquals(100, balance(fixture.student().id()));
        owner.client().expect("POST", path + "/utilizar", null, 409);
    }

    @Test
    void expiredCouponsAppearInFiltersBeforeTheJobAndRemainDebited() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var company = data.partner("EMPRESA");
        var beneficiary = data.partner("BENEFICIARIA");
        var advantage = data.advantage(company, 30);
        data.transfer(fixture, 100, "Reconhecimento");
        var coupon = data.redeem(fixture.student(), advantage);
        String path = "/cupons/" + coupon.path("code").asString();
        String id = coupon.path("id").asString();
        jdbc.update("update coupons set date=UTC_TIMESTAMP(6), expires_at=UTC_TIMESTAMP(6)+interval 12 hour where id=?", id);

        var expired = student.ok("GET", "/cupons?status=EXPIRADO", null);
        assertEquals(1, expired.path("summary").path("expired").asLong());
        assertEquals("EXPIRADO", expired.path("items").get(0).path("status").asString());
        assertEquals(0, student.ok("GET", "/cupons?status=VALIDO", null).path("total").asInt());
        assertEquals("EXPIRADO", company.client().ok("GET", path, null).path("status").asString());
        assertEquals("VALIDO", jdbc.queryForObject("select status from coupons where id=?", String.class, id));
        student.expect("POST", path + "/cancelar", null, 409);
        student.expect("POST", "/gamificacao" + path + "/doar", Map.of("beneficiaryId", beneficiary.id()), 409);
        ConcurrentTestActions.together(
                () -> company.client().expect("POST", path + "/utilizar", null, 409),
                () -> {
                    jobs.run();
                    return company.client().ok("GET", path, null);
                });
        assertEquals("EXPIRADO", jdbc.queryForObject("select status from coupons where id=?", String.class, id));
        assertNotNull(jdbc.queryForObject("select closed_at from coupons where id=?", java.sql.Timestamp.class, id));
        assertEquals(70, balance(fixture.student().id()));
    }

    @Test
    void legacyCouponWithStrategyDataRemainsUsableAndCannotBeCanceled() throws Exception {
        var fixture = data.academic();
        var company = data.partner("EMPRESA");
        data.transfer(fixture, 100, "Reconhecimento");
        var advantage = data.advantage(company, 30);
        var coupon = data.redeem(fixture.student(), advantage);
        jdbc.update("update coupons set lifecycle_managed=b'0' where id=?", coupon.path("id").asString());
        String path = "/cupons/" + coupon.path("code").asString();
        fixture.student().client().expect("POST", path + "/cancelar", null, 409);
        assertEquals("UTILIZADO", company.client().ok("POST", path + "/utilizar", null).path("status").asString());
    }

    @Test
    void failedRefundLeavesTheCouponAvailable() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var company = data.partner("EMPRESA");
        data.transfer(fixture, 100, "Reconhecimento");
        var coupon = data.redeem(fixture.student(), data.advantage(company, 30));
        String path = "/cupons/" + coupon.path("code").asString();
        jdbc.update("update accounts set balance=? where id=?", MAX_COINS, fixture.student().id());

        student.expect("POST", path + "/cancelar", null, 409);
        var checked = company.client().ok("GET", path, null);
        assertEquals("VALIDO", checked.path("status").asString());
        assertTrue(checked.path("closedAt").isNull());
        assertEquals(0, student.ok("GET", "/conta/extrato?kind=ESTORNO_RESGATE", null).path("total").asInt());
    }

    @Test
    void onlyOneEligibleActionClosesACoupon() throws Exception {
        var fixture = data.academic();
        var student = fixture.student().client();
        var company = data.partner("EMPRESA");
        var beneficiary = data.partner("BENEFICIARIA");
        var advantage = data.advantage(company, 30);
        data.transfer(fixture, 100, "Reconhecimento");
        var otherSession = data.authenticated(fixture.student());
        for (boolean donation : List.of(false, true)) {
            var coupon = data.redeem(fixture.student(), advantage);
            String path = "/cupons/" + coupon.path("code").asString();
            var results = ConcurrentTestActions.together(
                    () -> student.call("POST", path + "/cancelar", null, null).statusCode(),
                    () -> donation ? otherSession.call("POST", "/gamificacao" + path + "/doar",
                            Map.of("beneficiaryId", beneficiary.id()), null).statusCode()
                            : company.client().call("POST", path + "/utilizar", null, null).statusCode());
            assertEquals(List.of(200, 409), results.stream().sorted().toList());
            String expected = results.getFirst() == 200 ? "CANCELADO" : donation ? "DOADO" : "UTILIZADO";
            assertEquals(expected, company.client().ok("GET", path, null).path("status").asString());
        }
    }

    private long balance(String id) {
        return jdbc.queryForObject("select balance from accounts where id=?", Long.class, id);
    }

}
