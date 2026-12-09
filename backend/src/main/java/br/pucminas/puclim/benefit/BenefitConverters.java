package br.pucminas.puclim.benefit;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public final class BenefitConverters {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private BenefitConverters() {
    }

    @Converter
    public static class Policy implements AttributeConverter<BenefitPolicyConfig, String> {
        @Override
        public String convertToDatabaseColumn(BenefitPolicyConfig value) {
            return value == null ? null : JSON.writeValueAsString(value);
        }

        @Override
        public BenefitPolicyConfig convertToEntityAttribute(String value) {
            return value == null ? null : JSON.readValue(value, BenefitPolicyConfig.class);
        }
    }

    @Converter
    public static class Snapshot implements AttributeConverter<BenefitSnapshot, String> {
        @Override
        public String convertToDatabaseColumn(BenefitSnapshot value) {
            return value == null ? null : JSON.writeValueAsString(value);
        }

        @Override
        public BenefitSnapshot convertToEntityAttribute(String value) {
            return value == null ? null : JSON.readValue(value, BenefitSnapshot.class);
        }
    }

    @Converter
    public static class Additionals implements AttributeConverter<java.util.List<AdditionalBenefitConfig>, String> {
        @Override
        public String convertToDatabaseColumn(java.util.List<AdditionalBenefitConfig> value) {
            return value == null ? null : JSON.writeValueAsString(value);
        }

        @Override
        public java.util.List<AdditionalBenefitConfig> convertToEntityAttribute(String value) {
            return value == null ? java.util.List.of()
                    : JSON.readValue(value, new TypeReference<java.util.List<AdditionalBenefitConfig>>() {});
        }
    }
}
