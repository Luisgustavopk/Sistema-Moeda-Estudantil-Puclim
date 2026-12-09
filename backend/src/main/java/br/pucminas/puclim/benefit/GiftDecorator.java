package br.pucminas.puclim.benefit;

import java.util.ArrayList;

public final class GiftDecorator extends BenefitDecorator {
    private final AdditionalBenefitConfig config;

    public GiftDecorator(BenefitComponent inner, AdditionalBenefitConfig config) {
        super(inner);
        this.config = config;
    }

    @Override
    protected BenefitResult apply(BenefitResult result) {
        if (!result.eligible())
            return result;
        var snapshot = result.benefit();
        var grants = new ArrayList<>(snapshot.additionalBenefits());
        grants.add(new GrantedAdditionalBenefit(config.key(), config.type(), config.position(), 0, config.gift()));
        return BenefitComposer.withGrants(result, grants);
    }
}
