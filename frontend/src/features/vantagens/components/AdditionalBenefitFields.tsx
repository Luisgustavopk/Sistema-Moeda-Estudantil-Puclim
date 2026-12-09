import { ArrowDown, ArrowUp, Plus, Trash2 } from 'lucide-react'
import { useFieldArray, useWatch, type UseFormReturn } from 'react-hook-form'
import { Button } from '@/shared/components/ui/Button'
import { Field } from '@/shared/components/ui/Field'
import { Select } from '@/shared/components/ui/Select'
import type { AdditionalBenefitType } from '@/shared/types/domain'
import type { AdvantageFormValues } from '../schemas/vantagem.schema'

const typeLabels: Record<AdditionalBenefitType, string> = {
  BRINDE: 'Brinde',
  DESCONTO_EXTRA: 'Desconto extra em Pucoins',
  CASHBACK: 'Cashback',
}

export function AdditionalBenefitFields({
  form,
}: {
  form: UseFormReturn<AdvantageFormValues>
}) {
  const { control, register, setValue, getValues, formState } = form
  const additions = useFieldArray({
    control,
    name: 'additionalBenefits',
  })
  const values = useWatch({ control, name: 'additionalBenefits' })
  const errors = formState.errors.additionalBenefits
  const listError = errors?.root?.message ?? errors?.message

  function reindex() {
    const values = getValues('additionalBenefits')
    values.forEach((value, position) => {
      if (value.position !== position)
        setValue(`additionalBenefits.${position}.position`, position, {
          shouldDirty: true,
        })
    })
  }

  function move(from: number, to: number) {
    additions.move(from, to)
    reindex()
  }

  return (
    <fieldset className="form-grid full min-w-0">
      <legend className="mb-3 font-semibold">Benefícios adicionais</legend>
      <p className="small muted full">
        Os adicionais são aplicados na ordem exibida. Descontos reduzem o custo
        calculado pela política principal.
      </p>
      {additions.fields.map((addition, index) => {
        const type = values?.[index]?.type ?? addition.type
        const itemErrors = errors?.[index]
        return (
          <fieldset
            key={addition.id}
            className="form-grid full min-w-0"
            aria-label={`Adicional ${index + 1}`}
          >
            <legend className="mb-2 text-sm font-semibold">
              Adicional {index + 1} · {typeLabels[type]}
            </legend>
            <Field
              id={`additional-type-${addition.id}`}
              label="Tipo de adicional"
              className="full"
              error={itemErrors?.type?.message}
            >
              <Select
                id={`additional-type-${addition.id}`}
                value={type}
                onValueChange={(value) => {
                  const newType = value as AdditionalBenefitType
                  setValue(`additionalBenefits.${index}.type`, newType, {
                    shouldDirty: true,
                    shouldValidate: true,
                  })
                  setValue(`additionalBenefits.${index}.gift`, undefined)
                  setValue(
                    `additionalBenefits.${index}.discountCoins`,
                    undefined,
                  )
                  setValue(
                    `additionalBenefits.${index}.cashbackCoins`,
                    undefined,
                  )
                }}
              >
                {Object.entries(typeLabels).map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </Select>
            </Field>
            {type === 'BRINDE' && (
              <Field
                id={`additional-gift-${addition.id}`}
                label="Brinde concedido"
                className="full"
                error={itemErrors?.gift?.message}
              >
                <input
                  id={`additional-gift-${addition.id}`}
                  maxLength={200}
                  {...register(`additionalBenefits.${index}.gift`)}
                />
              </Field>
            )}
            {type === 'DESCONTO_EXTRA' && (
              <Field
                id={`additional-discount-${addition.id}`}
                label="Desconto adicional em Pucoins"
                error={itemErrors?.discountCoins?.message}
              >
                <input
                  id={`additional-discount-${addition.id}`}
                  type="number"
                  min="1"
                  step="1"
                  {...register(`additionalBenefits.${index}.discountCoins`, {
                    setValueAs: (value) =>
                      value === '' || value == null ? undefined : Number(value),
                  })}
                />
              </Field>
            )}
            {type === 'CASHBACK' && (
              <Field
                id={`additional-cashback-${addition.id}`}
                label="Cashback prometido em Pucoins"
                hint="Fica pendente até haver uma fonte de financiamento autorizada."
                error={itemErrors?.cashbackCoins?.message}
              >
                <input
                  id={`additional-cashback-${addition.id}`}
                  type="number"
                  min="1"
                  step="1"
                  {...register(`additionalBenefits.${index}.cashbackCoins`, {
                    setValueAs: (value) =>
                      value === '' || value == null ? undefined : Number(value),
                  })}
                />
              </Field>
            )}
            <div className="full flex flex-wrap gap-2">
              <Button
                type="button"
                variant="ghost"
                aria-label={`Mover adicional ${index + 1} para cima`}
                disabled={index === 0}
                onClick={() => move(index, index - 1)}
              >
                <ArrowUp size={16} aria-hidden="true" /> Subir
              </Button>
              <Button
                type="button"
                variant="ghost"
                aria-label={`Mover adicional ${index + 1} para baixo`}
                disabled={index === additions.fields.length - 1}
                onClick={() => move(index, index + 1)}
              >
                <ArrowDown size={16} aria-hidden="true" /> Descer
              </Button>
              <Button
                type="button"
                variant="ghost"
                onClick={() => {
                  additions.remove(index)
                  reindex()
                }}
              >
                <Trash2 size={16} aria-hidden="true" /> Remover adicional{' '}
                {index + 1}
              </Button>
              <input
                type="hidden"
                {...register(`additionalBenefits.${index}.key`)}
              />
              <input
                type="hidden"
                {...register(`additionalBenefits.${index}.position`, {
                  valueAsNumber: true,
                })}
              />
            </div>
          </fieldset>
        )
      })}
      {listError && (
        <p className="field-error full" role="alert">
          {listError}
        </p>
      )}
      <div className="full">
        <Button
          type="button"
          variant="secondary"
          disabled={additions.fields.length >= 20}
          onClick={() =>
            additions.append({
              key: crypto.randomUUID(),
              type: 'BRINDE',
              position: additions.fields.length,
              gift: '',
            })
          }
        >
          <Plus size={16} aria-hidden="true" /> Adicionar benefício
        </Button>
      </div>
    </fieldset>
  )
}
