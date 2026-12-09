package br.pucminas.puclim.benefit;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record BenefitSnapshot(BenefitPolicyConfig.Type type, int version, long baseCost, long cost,
        BigDecimal percentage, BigDecimal referencePrice, BigDecimal monetaryDiscount, String gift,
        List<GrantedAdditionalBenefit> additionalBenefits) {
}
