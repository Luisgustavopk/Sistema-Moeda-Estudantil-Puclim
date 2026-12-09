package br.pucminas.puclim.benefit;

import java.util.List;

import org.springframework.stereotype.Component;

@Component
public class BenefitComposer {
    public BenefitResult compose(BenefitResult base, List<AdditionalBenefitConfig> additions) {
        BenefitComponent component = new BaseBenefit(base);
        if (base.eligible()) {
            for (var addition : additions.stream()
                    .sorted(java.util.Comparator.comparingInt(AdditionalBenefitConfig::position)).toList()) {
                component = switch (addition.type()) {
                    case BRINDE -> new GiftDecorator(component, addition);
                    case DESCONTO_EXTRA -> new ExtraDiscountDecorator(component, addition);
                    case CASHBACK -> new CashbackDecorator(component, addition);
                };
            }
        }
        return component.evaluate();
    }

    static BenefitResult withGrants(BenefitResult result, List<GrantedAdditionalBenefit> grants) {
        return withGrants(result, grants, result.benefit().cost());
    }

    static BenefitResult withGrants(BenefitResult result, List<GrantedAdditionalBenefit> grants, long cost) {
        var old = result.benefit();
        var benefit = new BenefitSnapshot(old.type(), old.version(), old.baseCost(), cost, old.percentage(),
                old.referencePrice(), old.monetaryDiscount(), old.gift(), List.copyOf(grants));
        return new BenefitResult(result.eligible(), benefit);
    }
}
