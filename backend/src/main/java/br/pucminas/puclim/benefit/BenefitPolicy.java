package br.pucminas.puclim.benefit;

import java.math.BigDecimal;

interface BenefitPolicy {
    BenefitPolicyConfig.Type type();

    BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost);

    Adjustment calculate(BenefitContext context);

    default boolean requiresMerit() {
        return false;
    }

    record BenefitContext(BenefitPolicyConfig config, long merit) {
    }

    record Adjustment(boolean eligible, long coinDiscount, BigDecimal monetaryDiscount, String gift) {
        static Adjustment coins(long discount) {
            return new Adjustment(true, discount, null, null);
        }
    }
}
