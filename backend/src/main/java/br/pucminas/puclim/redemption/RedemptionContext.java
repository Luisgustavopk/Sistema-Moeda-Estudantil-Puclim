package br.pucminas.puclim.redemption;

import java.time.Instant;
import java.util.Map;

import br.pucminas.puclim.entity.Coupon;
import br.pucminas.puclim.exception.ApiException;

public final class RedemptionContext {
    private static final Map<RedemptionStatus, RedemptionState> STATES = Map.of(
            RedemptionStatus.SOLICITADO, new RequestedState(),
            RedemptionStatus.VALIDO, new AwaitingUseState(),
            RedemptionStatus.UTILIZADO, TerminalState.CONFIRMED,
            RedemptionStatus.DOADO, TerminalState.DONATED,
            RedemptionStatus.CANCELADO, TerminalState.CANCELED,
            RedemptionStatus.EXPIRADO, TerminalState.EXPIRED);

    private final Coupon coupon;

    public RedemptionContext(Coupon coupon) {
        this.coupon = coupon;
    }

    public String effectiveStatus(Instant now) {
        return state().canExpire(coupon, now) ? RedemptionStatus.EXPIRADO.name() : coupon.status;
    }

    public void issue(Instant now, Long validitySeconds) {
        coupon.status = state().issue().name();
        coupon.lifecycleManaged = true;
        coupon.date = now;
        coupon.expiresAt = validitySeconds == null ? null : now.plusSeconds(validitySeconds);
    }

    public void confirm(Instant now) {
        close(state().confirm(coupon, now), now);
        coupon.usedAt = now;
    }

    public void donate(Instant now) {
        close(state().donate(coupon, now), now);
    }

    public void cancel(Instant now) {
        close(state().cancel(coupon, now), now);
    }

    public void expire(Instant now) {
        if (state().canExpire(coupon, now))
            close(RedemptionStatus.EXPIRADO, now);
    }

    private RedemptionState state() {
        return STATES.get(RedemptionStatus.valueOf(coupon.status));
    }

    private void close(RedemptionStatus status, Instant now) {
        coupon.status = status.name();
        coupon.closedAt = now;
    }

    private static final class RequestedState implements RedemptionState {
        @Override
        public RedemptionStatus issue() {
            return RedemptionStatus.VALIDO;
        }
    }

    private static final class AwaitingUseState implements RedemptionState {
        @Override
        public RedemptionStatus confirm(Coupon coupon, Instant now) {
            requireWithinValidity(coupon, now);
            return RedemptionStatus.UTILIZADO;
        }

        @Override
        public RedemptionStatus donate(Coupon coupon, Instant now) {
            requireWithinValidity(coupon, now);
            return RedemptionStatus.DOADO;
        }

        @Override
        public RedemptionStatus cancel(Coupon coupon, Instant now) {
            requireWithinValidity(coupon, now);
            if (!coupon.lifecycleManaged)
                throw new ApiException(409, "Cupons emitidos antes da regra de cancelamento não podem ser cancelados.");
            return RedemptionStatus.CANCELADO;
        }

        @Override
        public boolean canExpire(Coupon coupon, Instant now) {
            return coupon.expiresAt != null && !now.isBefore(coupon.expiresAt);
        }

        private void requireWithinValidity(Coupon coupon, Instant now) {
            if (canExpire(coupon, now))
                throw new ApiException(409, "O prazo deste cupom venceu.");
        }
    }

    private enum TerminalState implements RedemptionState {
        CONFIRMED, DONATED, CANCELED, EXPIRED
    }
}
