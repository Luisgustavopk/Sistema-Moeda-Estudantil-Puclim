package br.pucminas.puclim.benefit;

import java.util.ArrayList;

import br.pucminas.puclim.exception.ApiException;

public final class ExtraDiscountDecorator extends BenefitDecorator {
    private final AdditionalBenefitConfig config;

    public ExtraDiscountDecorator(BenefitComponent inner, AdditionalBenefitConfig config) {
        super(inner);
        this.config = config;
    }

    @Override
    protected BenefitResult apply(BenefitResult result) {
        if (!result.eligible())
            return result;
        var snapshot = result.benefit();
        long cost = Math.subtractExact(snapshot.cost(), config.discountCoins());
        if (cost <= 0)
            throw new ApiException(409, "Esta vantagem está indisponível até a empresa ajustar os descontos.");
        var grants = new ArrayList<>(snapshot.additionalBenefits());
        grants.add(new GrantedAdditionalBenefit(config.key(), config.type(), config.position(),
                config.discountCoins(), "Desconto adicional de " + config.discountCoins() + " Pucoins"));
        return BenefitComposer.withGrants(result, grants, cost);
    }
}
