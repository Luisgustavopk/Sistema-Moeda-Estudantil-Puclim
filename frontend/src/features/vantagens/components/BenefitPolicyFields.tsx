import { Plus, Trash2 } from 'lucide-react'
import { useFieldArray, useWatch, type UseFormReturn } from 'react-hook-form'
import { Button } from '@/shared/components/ui/Button'
import { Field } from '@/shared/components/ui/Field'
import { Select } from '@/shared/components/ui/Select'
import type { BenefitPolicyType } from '@/shared/types/domain'
import type { AdvantageFormValues } from '../schemas/vantagem.schema'

const policyLabels: Record<BenefitPolicyType, string> = {
  CUSTO_FIXO: 'Custo fixo',
  DESCONTO_MOEDAS: 'Desconto em Pucoins',
  DESCONTO_PERCENTUAL: 'Desconto percentual em reais',
  BRINDE: 'Brinde',
  PROGRESSIVA: 'Desconto por faixas de mérito',
  MERITO: 'Resgate exclusivo por mérito',
}

export function BenefitPolicyFields({
  form,
}: {
  form: UseFormReturn<AdvantageFormValues>
}) {
  const { control, register, setValue, clearErrors, formState } = form
  const type = useWatch({ control, name: 'benefitPolicy.type' })
  const tiers = useFieldArray({ control, name: 'benefitPolicy.tiers' })
  const errors = formState.errors.benefitPolicy

  return (
    <fieldset className="form-grid full min-w-0">
      <legend className="mb-3 font-semibold">Política de benefício</legend>
      <Field id="benefit-policy" label="Tipo de benefício" className="full">
        <Select
          id="benefit-policy"
          value={type}
          onValueChange={(value) => {
            const type = value as BenefitPolicyType
            clearErrors('benefitPolicy')
            setValue('benefitPolicy', { type }, { shouldDirty: true })
            tiers.replace(
              type === 'PROGRESSIVA'
                ? [{ minimumMerit: 100, discountCoins: 1 }]
                : [],
            )
          }}
        >
          {Object.entries(policyLabels).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </Select>
      </Field>
      {(type === 'DESCONTO_MOEDAS' || type === 'MERITO') && (
        <Field
          id="benefit-discount"
          label="Desconto em Pucoins"
          error={errors?.discountCoins?.message}
        >
          <input
            id="benefit-discount"
            type="number"
            min="1"
            step="1"
            {...register('benefitPolicy.discountCoins', {
              valueAsNumber: true,
            })}
          />
        </Field>
      )}
      {type === 'MERITO' && (
        <Field
          id="benefit-merit"
          label="Mérito mínimo"
          hint="O aluno precisa ter recebido pelo menos essa quantidade de Pucoins elegíveis."
          error={errors?.minimumMerit?.message}
        >
          <input
            id="benefit-merit"
            type="number"
            min="1"
            step="1"
            {...register('benefitPolicy.minimumMerit', { valueAsNumber: true })}
          />
        </Field>
      )}
      {type === 'DESCONTO_PERCENTUAL' && (
        <>
          <Field
            id="benefit-price"
            label="Preço de referência (R$)"
            error={errors?.referencePrice?.message}
          >
            <input
              id="benefit-price"
              type="number"
              min="0.01"
              step="0.01"
              {...register('benefitPolicy.referencePrice', {
                valueAsNumber: true,
              })}
            />
          </Field>
          <Field
            id="benefit-percentage"
            label="Desconto (%)"
            error={errors?.percentage?.message}
          >
            <input
              id="benefit-percentage"
              type="number"
              min="0.01"
              max="100"
              step="0.01"
              {...register('benefitPolicy.percentage', { valueAsNumber: true })}
            />
          </Field>
        </>
      )}
      {type === 'BRINDE' && (
        <Field
          id="benefit-gift"
          label="Brinde oferecido"
          className="full"
          error={errors?.gift?.message}
        >
          <input
            id="benefit-gift"
            maxLength={200}
            {...register('benefitPolicy.gift')}
          />
        </Field>
      )}
      {type === 'PROGRESSIVA' && (
        <div className="form-grid full min-w-0">
          <p className="small muted full">
            Aumente o mérito mínimo e o desconto em cada faixa. Abaixo da
            primeira faixa, vale o custo-base.
          </p>
          {tiers.fields.map((tier, index) => (
            <fieldset key={tier.id} className="form-grid full min-w-0">
              <legend className="mb-2 text-sm font-semibold">
                Faixa {index + 1}
              </legend>
              <Field
                id={`tier-merit-${tier.id}`}
                label="Mérito mínimo"
                error={errors?.tiers?.[index]?.minimumMerit?.message}
              >
                <input
                  id={`tier-merit-${tier.id}`}
                  type="number"
                  min="1"
                  step="1"
                  {...register(`benefitPolicy.tiers.${index}.minimumMerit`, {
                    valueAsNumber: true,
                  })}
                />
              </Field>
              <Field
                id={`tier-discount-${tier.id}`}
                label="Desconto em Pucoins"
                error={errors?.tiers?.[index]?.discountCoins?.message}
              >
                <input
                  id={`tier-discount-${tier.id}`}
                  type="number"
                  min="1"
                  step="1"
                  {...register(`benefitPolicy.tiers.${index}.discountCoins`, {
                    valueAsNumber: true,
                  })}
                />
              </Field>
              {tiers.fields.length > 1 && (
                <div className="full">
                  <Button
                    type="button"
                    variant="ghost"
                    onClick={() => tiers.remove(index)}
                  >
                    <Trash2 size={16} aria-hidden="true" /> Remover faixa{' '}
                    {index + 1}
                  </Button>
                </div>
              )}
            </fieldset>
          ))}
          {errors?.tiers?.message && (
            <p className="field-error full" role="alert">
              {errors.tiers.message}
            </p>
          )}
          <div className="full">
            <Button
              type="button"
              variant="secondary"
              disabled={tiers.fields.length >= 20}
              onClick={() =>
                tiers.append({ minimumMerit: 100, discountCoins: 1 })
              }
            >
              <Plus size={16} aria-hidden="true" /> Adicionar faixa
            </Button>
          </div>
        </div>
      )}
    </fieldset>
  )
}
