package br.pucminas.puclim.benefit;

import java.util.ArrayList;

public final class CashbackDecorator extends BenefitDecorator {
    private final AdditionalBenefitConfig config;

    public CashbackDecorator(BenefitComponent inner, AdditionalBenefitConfig config) {
        super(inner);
        this.config = config;
    }

    @Override
    protected BenefitResult apply(BenefitResult result) {
        if (!result.eligible())
            return result;
        var grants = new ArrayList<>(result.benefit().additionalBenefits());
        grants.add(new GrantedAdditionalBenefit(config.key(), config.type(), config.position(),
                config.cashbackCoins(), "Cashback prometido de " + config.cashbackCoins() + " Pucoins"));
        return BenefitComposer.withGrants(result, grants);
    }
}
