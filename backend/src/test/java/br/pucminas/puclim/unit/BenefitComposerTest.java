package br.pucminas.puclim.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import br.pucminas.puclim.benefit.AdditionalBenefitConfig;
import br.pucminas.puclim.benefit.BenefitComposer;
import br.pucminas.puclim.benefit.BenefitPolicyConfig;
import br.pucminas.puclim.benefit.BenefitResult;
import br.pucminas.puclim.benefit.BenefitSnapshot;

class BenefitComposerTest {
    private final BenefitComposer composer = new BenefitComposer();

    @Test
    void decoratorsKeepConfiguredOrderAndApplyExtraDiscountToStrategyCost() {
        var base = new BenefitResult(true, new BenefitSnapshot(BenefitPolicyConfig.Type.DESCONTO_MOEDAS, 2,
                100, 80, null, null, null, null, List.of()));
        var additions = List.of(
                new AdditionalBenefitConfig("gift", AdditionalBenefitConfig.Type.BRINDE, 0, null, "Café", null),
                new AdditionalBenefitConfig("discount", AdditionalBenefitConfig.Type.DESCONTO_EXTRA, 1, 10L, null,
                        null));

        var result = composer.compose(base, additions);

        assertEquals(70, result.benefit().cost());
        assertEquals(List.of("gift", "discount"),
                result.benefit().additionalBenefits().stream().map(grant -> grant.key()).toList());
        assertEquals(0, result.benefit().additionalBenefits().getFirst().value());
        assertEquals(10, result.benefit().additionalBenefits().getLast().value());
    }

    @Test
    void ineligibleBaseDoesNotGrantAdditionalBenefits() {
        var base = new BenefitResult(false, new BenefitSnapshot(BenefitPolicyConfig.Type.MERITO, 1,
                100, 80, null, null, null, null, List.of()));
        var addition = new AdditionalBenefitConfig("cashback", AdditionalBenefitConfig.Type.CASHBACK, 0,
                null, null, 15L);

        var result = composer.compose(base, List.of(addition));

        assertEquals(false, result.eligible());
        assertEquals(0, result.benefit().additionalBenefits().size());
        assertEquals(80, result.benefit().cost());
    }
}
