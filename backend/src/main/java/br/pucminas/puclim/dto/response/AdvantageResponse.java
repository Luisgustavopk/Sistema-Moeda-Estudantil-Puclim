package br.pucminas.puclim.dto.response;

import br.pucminas.puclim.benefit.BenefitPolicyConfig;
import br.pucminas.puclim.benefit.AdditionalBenefitConfig;
import java.util.List;

public record AdvantageResponse(String id, String companyId, String companyName, String name, String description,
        String photo, String category, long cost, boolean active, BenefitPolicyConfig benefitPolicy,
        List<AdditionalBenefitConfig> additionalBenefits, Long validitySeconds) {
}
