package br.pucminas.puclim.dto.request;

import static br.pucminas.puclim.benefit.BenefitPolicyConfig.MAX_COINS;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RedemptionRequest(@Valid Quote quote) {
    public record Quote(@NotNull @Positive Integer version, @NotNull @Positive @Max(MAX_COINS) Long cost) {
    }
}
