package br.pucminas.puclim.benefit;

public final class BaseBenefit implements BenefitComponent {
    private final BenefitResult result;

    public BaseBenefit(BenefitResult result) {
        this.result = result;
    }

    @Override
    public BenefitResult evaluate() {
        return result;
    }
}
