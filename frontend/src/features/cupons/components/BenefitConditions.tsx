import type { BenefitSnapshot } from '@/shared/types/domain'
import { number } from '@/shared/utils/format'

const reais = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
})

export function BenefitConditions({
  benefit,
}: {
  benefit?: BenefitSnapshot | null
}) {
  if (!benefit) return null
  const discount = benefit.baseCost - benefit.cost
  return (
    <>
      {discount > 0 && (
        <p className="small muted">Desconto de {number(discount)} Pucoins.</p>
      )}
      {benefit.monetaryDiscount != null && (
        <p className="small muted">
          Desconto de {reais.format(benefit.monetaryDiscount)}
          {benefit.percentage != null && benefit.referencePrice != null
            ? ` (${number(benefit.percentage)}% sobre ${reais.format(benefit.referencePrice)})`
            : ''}{' '}
          no atendimento.
        </p>
      )}
      {benefit.gift && <p className="small muted">Brinde: {benefit.gift}</p>}
      {benefit.additionalBenefits?.map((grant) => (
        <p
          className="small muted"
          key={`${grant.key}-${grant.position}`}
          data-additional-benefit={grant.type}
        >
          Adicional {grant.position + 1}: {grant.description}
          {grant.value > 0 ? ` · ${number(grant.value)} Pucoins` : ''}
        </p>
      ))}
    </>
  )
}
