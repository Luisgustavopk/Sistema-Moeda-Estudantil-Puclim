package br.pucminas.puclim.benefit;

import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdditionalBenefitConfig(
        @NotBlank @Size(max = 80) @Pattern(regexp = "[A-Za-z0-9._:-]+") String key,
        @NotNull Type type,
        @NotNull @Min(0) @Max(19) Integer position,
        @Positive @Max(BenefitPolicyConfig.MAX_COINS) Long discountCoins,
        @Size(max = 200) String gift,
        @Positive @Max(BenefitPolicyConfig.MAX_COINS) Long cashbackCoins) {

    public enum Type {
        BRINDE, DESCONTO_EXTRA, CASHBACK
    }
}
