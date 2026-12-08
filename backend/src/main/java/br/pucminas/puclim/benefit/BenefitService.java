package br.pucminas.puclim.benefit;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import br.pucminas.puclim.entity.Advantage;
import br.pucminas.puclim.repository.GamificationRepository;

@Service
public class BenefitService {
    private final Map<BenefitPolicyConfig.Type, BenefitPolicy> policies;
    private final GamificationRepository gamification;

    BenefitService(List<BenefitPolicy> policies, GamificationRepository gamification) {
        this.policies = policies.stream()
                .collect(Collectors.toUnmodifiableMap(BenefitPolicy::type, Function.identity()));
        this.gamification = gamification;
    }

    public BenefitPolicyConfig normalize(BenefitPolicyConfig config, long baseCost) {
        return policies.get(config.type()).normalize(config, baseCost);
    }

    public BenefitResult calculate(Advantage advantage, String studentId) {
        var config = advantage.policy();
        var policy = policies.get(config.type());
        long merit = policy.requiresMerit() ? gamification.totalEligibleReceived(studentId) : 0;
        var adjustment = policy.calculate(new BenefitPolicy.BenefitContext(config, merit));
        long cost = Math.subtractExact(advantage.cost, adjustment.coinDiscount());
        if (cost <= 0)
            throw new IllegalStateException("A política calculou um custo inválido.");
        return new BenefitResult(adjustment.eligible(), new BenefitSnapshot(config.type(), advantage.benefitVersion,
                advantage.cost, cost, config.percentage(), config.referencePrice(),
                adjustment.monetaryDiscount(), adjustment.gift()));
    }

    public record BenefitResult(boolean eligible, BenefitSnapshot benefit) {
    }
}
