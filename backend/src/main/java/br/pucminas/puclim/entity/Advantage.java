package br.pucminas.puclim.entity;

import java.util.UUID;
import java.util.List;

import br.pucminas.puclim.benefit.BenefitConverters;
import br.pucminas.puclim.benefit.AdditionalBenefitConfig;
import br.pucminas.puclim.benefit.BenefitPolicyConfig;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "advantages")
public class Advantage {
    @Id
    public String id = UUID.randomUUID().toString();
    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id")
    public Partner company;
    @Column(nullable = false, length = 100)
    public String name;
    @Column(nullable = false, length = 1000)
    public String description;
    @Column(nullable = false, length = 300)
    public String photo;
    @Column(nullable = false, length = 30)
    public String category;
    public long cost;
    public boolean active = true;
    @Convert(converter = BenefitConverters.Policy.class)
    @Column(length = 4096)
    public BenefitPolicyConfig benefitPolicy;
    @Convert(converter = BenefitConverters.Additionals.class)
    @Column(name = "additional_benefits", columnDefinition = "TEXT")
    public List<AdditionalBenefitConfig> additionalBenefits = List.of();
    @Column(nullable = false)
    public int benefitVersion = 1;
    public Long validitySeconds;

    public BenefitPolicyConfig policy() {
        return benefitPolicy == null ? BenefitPolicyConfig.FIXED : benefitPolicy;
    }
}
