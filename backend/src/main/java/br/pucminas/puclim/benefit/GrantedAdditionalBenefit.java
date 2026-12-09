package br.pucminas.puclim.benefit;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record GrantedAdditionalBenefit(String key, AdditionalBenefitConfig.Type type, int position, long value,
        String description) {
}
