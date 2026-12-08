package br.pucminas.puclim.redemption;

import java.time.Instant;

import br.pucminas.puclim.entity.Coupon;
import br.pucminas.puclim.exception.ApiException;

interface RedemptionState {
    default RedemptionStatus issue() {
        throw unavailable();
    }

    default RedemptionStatus confirm(Coupon coupon, Instant now) {
        throw unavailable();
    }

    default RedemptionStatus donate(Coupon coupon, Instant now) {
        throw unavailable();
    }

    default RedemptionStatus cancel(Coupon coupon, Instant now) {
        throw unavailable();
    }

    default boolean canExpire(Coupon coupon, Instant now) {
        return false;
    }

    private static ApiException unavailable() {
        return new ApiException(409, "O cupom não está disponível para esta ação.");
    }
}
