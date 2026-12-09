package br.pucminas.puclim.service;

import br.pucminas.puclim.dto.request.AdvantageRequest;
import br.pucminas.puclim.dto.response.AdvantageResponse;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.pucminas.puclim.benefit.BenefitService;
import br.pucminas.puclim.entity.Account;
import br.pucminas.puclim.entity.Advantage;
import br.pucminas.puclim.entity.ImageAsset;
import br.pucminas.puclim.entity.Partner;
import br.pucminas.puclim.exception.ApiException;
import br.pucminas.puclim.mapper.DomainMapper;
import br.pucminas.puclim.repository.AdvantageRepository;
import br.pucminas.puclim.repository.ImageAssetRepository;

@Service
@Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
public class AdvantageService {
    private final AccountService identity;
    private final AdvantageRepository advantages;
    private final ImageAssetRepository images;
    private final BenefitService benefits;

    public AdvantageService(AccountService a, AdvantageRepository v, ImageAssetRepository i, BenefitService benefits) {
        identity = a;
        advantages = v;
        images = i;
        this.benefits = benefits;
    }

    @Transactional(readOnly = true)
    public List<AdvantageResponse> list(boolean own) {
        if (own) {
            Partner p = identity.requirePartner("EMPRESA");
            return advantages.own(p.id).stream().map(DomainMapper::advantage).toList();
        }
        identity.require("ALUNO");
        return advantages.catalog().stream().map(DomainMapper::advantage).toList();
    }

    public AdvantageResponse save(String id, AdvantageRequest input) {
        Partner company = identity.requirePartner("EMPRESA");
        Account owner = identity.locked(company.id);
        if (!owner.active)
            throw ApiException.forbidden();
        String prefix = "/api/uploads/imagens/";
        if (!input.photo().startsWith(prefix))
            throw ApiException.bad("Envie a imagem pelo upload do sistema.");
        ImageAsset image = images.findByFilename(input.photo().substring(prefix.length()))
                .orElseThrow(() -> ApiException.bad("Imagem inválida."));
        if (!image.owner.id.equals(company.id))
            throw ApiException.forbidden();
        Advantage v = id == null ? new Advantage() : advantages.lock(id).orElseThrow(ApiException::missing);
        if (id != null && !v.company.id.equals(company.id))
            throw ApiException.forbidden();
        var policy = benefits.normalize(input.benefitPolicy() == null ? v.policy() : input.benefitPolicy(), input.cost());
        var configuredBenefits = input.additionalBenefits() == null ? v.additionalBenefits : input.additionalBenefits();
        var additionalBenefits = benefits.normalizeAdditionalBenefits(configuredBenefits, policy, input.cost());
        if (id != null && (v.cost != input.cost() || !v.policy().equals(policy)
                || !Objects.equals(v.validitySeconds, input.validitySeconds())
                || !Objects.equals(v.additionalBenefits, additionalBenefits)))
            v.benefitVersion = Math.incrementExact(v.benefitVersion);
        v.company = company;
        v.name = input.name().trim();
        v.description = input.description().trim();
        v.photo = input.photo();
        v.category = input.category();
        v.cost = input.cost();
        v.active = input.active();
        v.benefitPolicy = policy;
        v.additionalBenefits = List.copyOf(additionalBenefits);
        v.validitySeconds = input.validitySeconds();
        advantages.save(v);
        return DomainMapper.advantage(v);
    }

    public void delete(String id) {
        Partner p = identity.requirePartner("EMPRESA");
        identity.locked(p.id);
        Advantage v = advantages.lock(id).orElseThrow(ApiException::missing);
        if (!v.company.id.equals(p.id))
            throw ApiException.forbidden();
        v.active = false;
    }
}
