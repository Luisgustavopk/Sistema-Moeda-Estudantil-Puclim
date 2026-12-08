import type { Account, RedemptionPreview } from '@/shared/types/domain'
import { ApiError } from '../errors'
import type { DemoStore } from './store'

export function demoAdvantageForRedemption(store: DemoStore, id: string) {
  const advantage = store.advantages.find(
    (value) => value.id === id && value.active,
  )
  if (
    !advantage ||
    !store.accounts.some(
      (value) => value.id === advantage.companyId && value.active,
    )
  )
    throw new ApiError('Esta vantagem não está mais disponível.', 409)
  return advantage
}

const eligibleCredits = new Set([
  'RECEBIMENTO',
  'MISSAO',
  'BONUS',
  'RECOMPENSA',
  'PREMIO',
])

export function demoBenefitPreview(
  store: DemoStore,
  account: Account,
  advantage: DemoStore['advantages'][number],
): RedemptionPreview {
  const policy = advantage.benefitPolicy ?? { type: 'CUSTO_FIXO' }
  const merit = (store.transactions[account.id] ?? [])
    .filter((entry) => entry.amount > 0 && eligibleCredits.has(entry.kind))
    .reduce((total, entry) => total + entry.amount, 0)
  let eligible = true
  let cost = advantage.cost
  let monetaryDiscount: number | undefined
  switch (policy.type) {
    case 'DESCONTO_MOEDAS':
      cost -= policy.discountCoins ?? 0
      break
    case 'DESCONTO_PERCENTUAL': {
      const cents = BigInt(Math.round((policy.referencePrice ?? 0) * 100))
      const basisPoints = BigInt(Math.round((policy.percentage ?? 0) * 100))
      monetaryDiscount = Number((cents * basisPoints + 5000n) / 10000n) / 100
      break
    }
    case 'PROGRESSIVA': {
      const tier = policy.tiers?.findLast(
        ({ minimumMerit }) => merit >= minimumMerit,
      )
      cost -= tier?.discountCoins ?? 0
      break
    }
    case 'MERITO':
      eligible = merit >= (policy.minimumMerit ?? 0)
      if (eligible) cost -= policy.discountCoins ?? 0
      break
  }
  return {
    balance: account.balance,
    eligible,
    validitySeconds: advantage.validitySeconds,
    benefit: {
      type: policy.type,
      version: advantage.benefitVersion ?? 1,
      baseCost: advantage.cost,
      cost,
      percentage: policy.percentage,
      referencePrice: policy.referencePrice,
      monetaryDiscount,
      gift: policy.gift,
    },
  }
}
