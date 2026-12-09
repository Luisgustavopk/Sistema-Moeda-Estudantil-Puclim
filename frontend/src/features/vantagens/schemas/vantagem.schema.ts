import { z } from 'zod'

export const secondsPerDay = 86_400
const validityDays = z
  .number({ invalid_type_error: 'Informe a validade em dias.' })
  .min(1 / secondsPerDay, 'Informe um prazo de pelo menos um segundo.')
  .max(365, 'Informe um prazo de até 365 dias.')
  .optional()

const coins = z
  .number({ invalid_type_error: 'Informe uma quantidade inteira.' })
  .int('Use uma quantidade inteira.')
  .positive('Use um valor maior que zero.')
  .max(Number.MAX_SAFE_INTEGER, 'Valor acima do limite permitido.')

const decimal = z
  .number({ invalid_type_error: 'Informe um valor.' })
  .positive('Use um valor maior que zero.')
  .multipleOf(0.01, 'Use até duas casas decimais.')

const benefitPolicySchema = z.object({
  type: z.enum([
    'CUSTO_FIXO',
    'DESCONTO_MOEDAS',
    'DESCONTO_PERCENTUAL',
    'BRINDE',
    'PROGRESSIVA',
    'MERITO',
  ]),
  discountCoins: coins.optional(),
  minimumMerit: coins.optional(),
  percentage: decimal.max(100, 'Use um percentual de até 100%.').optional(),
  referencePrice: decimal.max(9_999_999_999.99).optional(),
  gift: z.string().trim().max(200, 'Use até 200 caracteres.').optional(),
  tiers: z
    .array(z.object({ minimumMerit: coins, discountCoins: coins }))
    .max(20)
    .optional(),
})

const additionalBenefitSchema = z.object({
  key: z.string().min(1).max(80).regex(/^[A-Za-z0-9._:-]+$/),
  type: z.enum(['BRINDE', 'DESCONTO_EXTRA', 'CASHBACK']),
  position: z.number().int().min(0).max(19),
  discountCoins: coins.optional(),
  gift: z.string().trim().max(200).optional(),
  cashbackCoins: coins.optional(),
})

export const advantageSchema = z
  .object({
    name: z.string().trim().min(3, 'Informe o nome da vantagem.').max(100),
    description: z
      .string()
      .trim()
      .min(10, 'Descreva a vantagem em pelo menos 10 caracteres.')
      .max(1000),
    cost: coins,
    photo: z.string().min(1, 'Adicione uma foto.'),
    category: z.enum(['Alimentação', 'Material', 'Eventos', 'Descontos']),
    active: z.boolean(),
    benefitPolicy: benefitPolicySchema,
    additionalBenefits: z.array(additionalBenefitSchema).max(20),
    validityDays,
  })
  .superRefine(({ cost, benefitPolicy: policy, additionalBenefits }, ctx) => {
    const issue = (path: (string | number)[], message: string) =>
      ctx.addIssue({
        code: 'custom',
        path: ['benefitPolicy', ...path],
        message,
      })
    const validDiscount = (discount?: number) =>
      discount != null && discount < cost
    const discountMessage = 'Informe um desconto menor que o custo-base.'

    switch (policy.type) {
      case 'DESCONTO_MOEDAS':
      case 'MERITO':
        if (!validDiscount(policy.discountCoins))
          issue(['discountCoins'], discountMessage)
        if (policy.type === 'MERITO' && policy.minimumMerit == null)
          issue(['minimumMerit'], 'Informe o mérito mínimo.')
        break
      case 'DESCONTO_PERCENTUAL':
        if (policy.percentage == null)
          issue(['percentage'], 'Informe o percentual.')
        if (policy.referencePrice == null)
          issue(['referencePrice'], 'Informe o preço de referência.')
        break
      case 'BRINDE':
        if (!policy.gift) issue(['gift'], 'Descreva o brinde.')
        break
      case 'PROGRESSIVA': {
        if (!policy.tiers?.length)
          issue(['tiers'], 'Adicione uma faixa de mérito.')
        for (const [index, tier] of (policy.tiers ?? []).entries()) {
          const previous = policy.tiers?.[index - 1]
          if (!validDiscount(tier.discountCoins))
            issue(['tiers', index, 'discountCoins'], discountMessage)
          else if (previous && tier.discountCoins <= previous.discountCoins)
            issue(
              ['tiers', index, 'discountCoins'],
              'O desconto deve aumentar a cada faixa.',
            )
          if (previous && tier.minimumMerit <= previous.minimumMerit)
            issue(
              ['tiers', index, 'minimumMerit'],
              'O mérito deve aumentar a cada faixa.',
            )
        }
        break
      }
    }

    const keys = new Set<string>()
    const positions = new Set<number>()
    let extraDiscount = 0
    for (const [index, item] of additionalBenefits.entries()) {
      if (keys.has(item.key))
        ctx.addIssue({
          code: 'custom',
          path: ['additionalBenefits', index, 'key'],
          message: 'Cada adicional precisa de uma chave única.',
        })
      keys.add(item.key)
      if (positions.has(item.position))
        ctx.addIssue({
          code: 'custom',
          path: ['additionalBenefits', index, 'position'],
          message: 'A posição de cada adicional precisa ser única.',
        })
      positions.add(item.position)
      const addIssue = (field: string, message: string) =>
        ctx.addIssue({
          code: 'custom',
          path: ['additionalBenefits', index, field],
          message,
        })
      if (item.type === 'BRINDE') {
        if (!item.gift?.trim() || item.discountCoins != null || item.cashbackCoins != null)
          addIssue('gift', 'Informe somente a descrição do brinde.')
      } else if (item.type === 'DESCONTO_EXTRA') {
        if (!validDiscount(item.discountCoins) || item.gift != null || item.cashbackCoins != null)
          addIssue('discountCoins', discountMessage)
        extraDiscount += item.discountCoins ?? 0
      } else if (item.cashbackCoins == null || item.gift != null || item.discountCoins != null) {
        addIssue('cashbackCoins', 'Informe somente o valor positivo do cashback.')
      }
    }
    additionalBenefits.forEach((item, index) => {
      if (item.position !== index)
        ctx.addIssue({
          code: 'custom',
          path: ['additionalBenefits', index, 'position'],
          message: 'A posição deve acompanhar a ordem exibida.',
        })
    })
    const policyDiscount =
      policy.type === 'DESCONTO_MOEDAS' || policy.type === 'MERITO'
        ? (policy.discountCoins ?? 0)
        : policy.type === 'PROGRESSIVA'
          ? (policy.tiers?.at(-1)?.discountCoins ?? 0)
          : 0
    if (extraDiscount >= cost - policyDiscount)
      ctx.addIssue({
        code: 'custom',
        path: ['additionalBenefits'],
        message: 'Os descontos combinados devem manter o custo final positivo.',
      })
  })

export type AdvantageFormValues = z.infer<typeof advantageSchema>
