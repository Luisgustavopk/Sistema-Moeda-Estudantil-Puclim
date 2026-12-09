package br.pucminas.puclim.dto.request;

import br.pucminas.puclim.benefit.BenefitPolicyConfig;
import br.pucminas.puclim.benefit.AdditionalBenefitConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AdvantageRequest(@NotBlank @Size(min = 3, max = 100) String name,
        @NotBlank @Size(min = 10, max = 1000) String description,
        @NotBlank @Size(max = 300) String photo,
        @NotBlank @Pattern(regexp = "Alimentação|Material|Eventos|Descontos") String category,
        @NotNull @Positive @Max(BenefitPolicyConfig.MAX_COINS) Long cost, @NotNull Boolean active,
        @Valid BenefitPolicyConfig benefitPolicy,
        @Size(max = 20) List<@NotNull @Valid AdditionalBenefitConfig> additionalBenefits,
        @Positive @Max(31_536_000) Long validitySeconds) {
}
