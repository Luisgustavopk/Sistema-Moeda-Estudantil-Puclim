package br.pucminas.puclim.benefit;

public abstract class BenefitDecorator implements BenefitComponent {
    protected final BenefitComponent inner;

    protected BenefitDecorator(BenefitComponent inner) {
        this.inner = inner;
    }

    @Override
    public final BenefitResult evaluate() {
        return apply(inner.evaluate());
    }

    protected abstract BenefitResult apply(BenefitResult result);
}
