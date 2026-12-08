package br.pucminas.puclim.dto.response;

import br.pucminas.puclim.benefit.BenefitSnapshot;

public record RedemptionPreview(long balance, boolean eligible, BenefitSnapshot benefit, Long validitySeconds) {
}
