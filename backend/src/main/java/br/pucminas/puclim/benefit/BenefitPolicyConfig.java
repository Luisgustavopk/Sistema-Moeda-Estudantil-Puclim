package br.pucminas.puclim.benefit;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record BenefitPolicyConfig(
        @NotNull Type type,
        @Positive @Max(MAX_COINS) Long discountCoins,
        @Positive @Max(MAX_COINS) Long minimumMerit,
        @Positive @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal percentage,
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal referencePrice,
        @Size(max = 200) String gift,
        @Size(max = 20) List<@NotNull @Valid Tier> tiers) {

    public static final long MAX_COINS = 9007199254740991L;

    public enum Type {
        CUSTO_FIXO, DESCONTO_MOEDAS, DESCONTO_PERCENTUAL, BRINDE, PROGRESSIVA, MERITO
    }

    public record Tier(
            @NotNull @Positive @Max(MAX_COINS) Long minimumMerit,
            @NotNull @Positive @Max(MAX_COINS) Long discountCoins) {
    }

    public static final BenefitPolicyConfig FIXED = new BenefitPolicyConfig(
            Type.CUSTO_FIXO, null, null, null, null, null, null);
}
