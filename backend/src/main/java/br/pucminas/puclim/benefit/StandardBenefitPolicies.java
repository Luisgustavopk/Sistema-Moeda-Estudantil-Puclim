package br.pucminas.puclim.benefit;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.stereotype.Component;

import br.pucminas.puclim.benefit.BenefitPolicyConfig.Type;
import br.pucminas.puclim.exception.ApiException;

final class StandardBenefitPolicies {
    private StandardBenefitPolicies() {
    }

    private static long coinDiscount(Long discount, long baseCost) {
        if (discount == null || discount <= 0 || discount >= baseCost)
            throw ApiException.bad("O desconto em Pucoins deve ser positivo e menor que o custo-base.");
        return discount;
    }

    @Component
    static class FixedCostPolicy implements BenefitPolicy {
        @Override
        public Type type() {
            return Type.CUSTO_FIXO;
        }

        @Override
        public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
            return BenefitPolicyConfig.FIXED;
        }

        @Override
        public Adjustment calculate(BenefitContext context) {
            return Adjustment.coins(0);
        }
    }

    @Component
    static class FixedCoinDiscountPolicy implements BenefitPolicy {
        @Override
        public Type type() {
            return Type.DESCONTO_MOEDAS;
        }

        @Override
        public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
            long discount = coinDiscount(config.discountCoins(), baseCost);
            return new BenefitPolicyConfig(type(), discount, null, null, null, null, null);
        }

        @Override
        public Adjustment calculate(BenefitContext context) {
            return Adjustment.coins(context.config().discountCoins());
        }
    }

    @Component
    static class PercentageDiscountPolicy implements BenefitPolicy {
        @Override
        public Type type() {
            return Type.DESCONTO_PERCENTUAL;
        }

        @Override
        public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
            if (config.percentage() == null || config.referencePrice() == null)
                throw ApiException.bad("Informe o percentual e o preço de referência em reais.");
            BigDecimal percentage = config.percentage().setScale(2);
            BigDecimal reference = config.referencePrice().setScale(2);
            return new BenefitPolicyConfig(type(), null, null, percentage, reference, null, null);
        }

        @Override
        public Adjustment calculate(BenefitContext context) {
            var config = context.config();
            BigDecimal discount = config.referencePrice().multiply(config.percentage())
                    .movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
            return new Adjustment(true, 0, discount, null);
        }
    }

    @Component
    static class GiftPolicy implements BenefitPolicy {
        @Override
        public Type type() {
            return Type.BRINDE;
        }

        @Override
        public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
            if (config.gift() == null || config.gift().isBlank())
                throw ApiException.bad("Descreva o brinde oferecido.");
            return new BenefitPolicyConfig(type(), null, null, null, null, config.gift().strip(), null);
        }

        @Override
        public Adjustment calculate(BenefitContext context) {
            return new Adjustment(true, 0, null, context.config().gift());
        }
    }

    @Component
    static class ProgressiveBenefitPolicy implements BenefitPolicy {
        @Override
        public Type type() {
            return Type.PROGRESSIVA;
        }

        @Override
        public boolean requiresMerit() {
            return true;
        }

        @Override
        public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
            var tiers = config.tiers();
            if (tiers == null || tiers.isEmpty())
                throw ApiException.bad("Informe pelo menos uma faixa de mérito.");
            long previousMerit = 0;
            long previousDiscount = 0;
            for (var tier : tiers) {
                long discount = coinDiscount(tier.discountCoins(), baseCost);
                if (tier.minimumMerit() <= previousMerit || discount <= previousDiscount)
                    throw ApiException.bad("Organize as faixas com mérito mínimo e descontos em ordem crescente.");
                previousMerit = tier.minimumMerit();
                previousDiscount = discount;
            }
            return new BenefitPolicyConfig(type(), null, null, null, null, null, List.copyOf(tiers));
        }

        @Override
        public Adjustment calculate(BenefitContext context) {
            long discount = 0;
            for (var tier : context.config().tiers()) {
                if (context.merit() < tier.minimumMerit())
                    break;
                discount = tier.discountCoins();
            }
            return Adjustment.coins(discount);
        }
    }

    @Component
    static class MeritBenefitPolicy implements BenefitPolicy {
        @Override
        public Type type() {
            return Type.MERITO;
        }

        @Override
        public boolean requiresMerit() {
            return true;
        }

        @Override
        public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
            if (config.minimumMerit() == null)
                throw ApiException.bad("Informe o mérito mínimo para resgatar a vantagem.");
            long discount = coinDiscount(config.discountCoins(), baseCost);
            return new BenefitPolicyConfig(type(), discount, config.minimumMerit(), null, null, null, null);
        }

        @Override
        public Adjustment calculate(BenefitContext context) {
            if (context.merit() < context.config().minimumMerit())
                return new Adjustment(false, 0, null, null);
            return Adjustment.coins(context.config().discountCoins());
        }
    }
}
