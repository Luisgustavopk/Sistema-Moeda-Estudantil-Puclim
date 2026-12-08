package br.pucminas.puclim.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import br.pucminas.puclim.entity.Coupon;
import br.pucminas.puclim.exception.ApiException;
import br.pucminas.puclim.redemption.RedemptionContext;

class RedemptionContextTest {
    @Test
    void expiryStartsAtTheDeadlineAndAllOwnerActionsAreRejected() {
        var coupon = new Coupon();
        var context = new RedemptionContext(coupon);
        var now = Instant.parse("2026-12-08T12:00:00Z");
        context.issue(now, 60L);
        var deadline = now.plusSeconds(60);

        context.expire(deadline.minusNanos(1));
        assertEquals("VALIDO", coupon.status);
        assertEquals("VALIDO", context.effectiveStatus(deadline.minusNanos(1)));
        assertEquals("EXPIRADO", context.effectiveStatus(deadline));
        assertEquals("EXPIRADO", context.effectiveStatus(deadline.plusSeconds(1)));
        assertThrows(ApiException.class, () -> context.confirm(deadline));
        assertThrows(ApiException.class, () -> context.donate(deadline));
        assertThrows(ApiException.class, () -> context.cancel(deadline));
        assertEquals("VALIDO", coupon.status);

        context.expire(deadline);
        context.expire(deadline.plusSeconds(1));
        assertEquals("EXPIRADO", coupon.status);
        assertEquals(deadline, coupon.closedAt);
    }
}
