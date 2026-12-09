package br.pucminas.puclim.benefit;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import br.pucminas.puclim.entity.Advantage;
import br.pucminas.puclim.exception.ApiException;
import br.pucminas.puclim.repository.GamificationRepository;

@Service
public class BenefitService {
    private final Map<BenefitPolicyConfig.Type, BenefitPolicy> policies;
    private final GamificationRepository gamification;
    private final BenefitComposer composer;

    BenefitService(List<BenefitPolicy> policies, GamificationRepository gamification, BenefitComposer composer) {
        this.policies = policies.stream()
                .collect(Collectors.toUnmodifiableMap(BenefitPolicy::type, Function.identity()));
        this.gamification = gamification;
        this.composer = composer;
    }

    public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
        return policies.get(config.type()).normalize(config, baseCost);
    }

    public List<AdditionalBenefitConfig> normalizeAdditionalBenefits(List<AdditionalBenefitConfig> input,
            BenefitPolicyConfig policy, long baseCost) {
        List<AdditionalBenefitConfig> configs = input == null ? List.of() : input;
        if (configs.size() > 20)
            throw ApiException.bad("Adicione no máximo 20 benefícios adicionais.");
        var keys = new java.util.HashSet<String>();
        var positions = new java.util.HashSet<Integer>();
        var normalized = new java.util.ArrayList<AdditionalBenefitConfig>();
        long extraDiscount = 0;
        for (var item : configs) {
            if (!keys.add(item.key()))
                throw ApiException.bad("Cada benefício adicional precisa de uma chave única.");
            if (!positions.add(item.position()))
                throw ApiException.bad("Cada benefício adicional precisa de uma posição única.");
            AdditionalBenefitConfig value = switch (item.type()) {
                case BRINDE -> {
                    if (item.gift() == null || item.gift().isBlank() || item.discountCoins() != null
                            || item.cashbackCoins() != null)
                        throw ApiException.bad("Informe somente a descrição do brinde adicional.");
                    yield new AdditionalBenefitConfig(item.key(), item.type(), item.position(), null,
                            item.gift().strip(), null);
                }
                case DESCONTO_EXTRA -> {
                    if (item.discountCoins() == null || item.discountCoins() <= 0
                            || item.discountCoins() >= baseCost || item.gift() != null || item.cashbackCoins() != null)
                        throw ApiException.bad("Informe somente um desconto adicional positivo em Pucoins.");
                    extraDiscount = Math.addExact(extraDiscount, item.discountCoins());
                    yield new AdditionalBenefitConfig(item.key(), item.type(), item.position(),
                            item.discountCoins(), null, null);
                }
                case CASHBACK -> {
                    if (item.cashbackCoins() == null || item.cashbackCoins() <= 0 || item.gift() != null
                            || item.discountCoins() != null)
                        throw ApiException.bad("Informe somente um valor de cashback positivo em Pucoins.");
                    yield new AdditionalBenefitConfig(item.key(), item.type(), item.position(), null, null,
                            item.cashbackCoins());
                }
            };
            normalized.add(value);
        }
        for (int position = 0; position < configs.size(); position++) {
            if (!positions.contains(position))
                throw ApiException.bad("As posições dos benefícios adicionais devem ser consecutivas a partir de zero.");
        }
        long policyDiscount = switch (policy.type()) {
            case DESCONTO_MOEDAS, MERITO -> policy.discountCoins() == null ? 0 : policy.discountCoins();
            case PROGRESSIVA -> policy.tiers() == null || policy.tiers().isEmpty() ? 0
                    : policy.tiers().getLast().discountCoins();
            default -> 0;
        };
        if (extraDiscount >= baseCost - policyDiscount)
            throw ApiException.bad("Os descontos combinados devem manter o custo final positivo.");
        return normalized.stream().sorted(java.util.Comparator.comparingInt(AdditionalBenefitConfig::position)).toList();
    }

    public BenefitResult calculate(Advantage advantage, String studentId) {
        var config = advantage.policy();
        var policy = policies.get(config.type());
        long merit = policy.requiresMerit() ? gamification.totalEligibleReceived(studentId) : 0;
        var adjustment = policy.calculate(new BenefitPolicy.BenefitContext(config, merit));
        long cost = Math.subtractExact(advantage.cost, adjustment.coinDiscount());
        if (cost <= 0)
            throw new IllegalStateException("A política calculou um custo inválido.");
        var base = new BenefitResult(adjustment.eligible(), new BenefitSnapshot(config.type(), advantage.benefitVersion,
                advantage.cost, cost, config.percentage(), config.referencePrice(),
                adjustment.monetaryDiscount(), adjustment.gift(), List.of()));
        return composer.compose(base, advantage.additionalBenefits == null ? List.of() : advantage.additionalBenefits);
    }
}
