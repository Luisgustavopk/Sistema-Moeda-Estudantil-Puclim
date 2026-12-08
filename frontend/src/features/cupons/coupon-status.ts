import type { Coupon } from '@/shared/types/domain'

export const couponStatusLabels: Record<Coupon['status'], string> = {
  VALIDO: 'Disponível para usar',
  UTILIZADO: 'Já utilizado',
  DOADO: 'Doado',
  CANCELADO: 'Cancelado',
  EXPIRADO: 'Expirado',
}

export const couponStatusFilters = [
  { value: 'VALIDO', label: 'Disponíveis' },
  { value: 'UTILIZADO', label: 'Utilizados' },
  { value: 'DOADO', label: 'Doados' },
  { value: 'CANCELADO', label: 'Cancelados' },
  { value: 'EXPIRADO', label: 'Expirados' },
] as const

export function formatValidity(seconds: number) {
  const units = [
    { seconds: 86_400, singular: 'dia', plural: 'dias' },
    { seconds: 3600, singular: 'hora', plural: 'horas' },
    { seconds: 60, singular: 'minuto', plural: 'minutos' },
    { seconds: 1, singular: 'segundo', plural: 'segundos' },
  ]
  const unit = units.find((unit) => seconds % unit.seconds === 0)
  if (!unit) return `${seconds} segundos`
  const amount = seconds / unit.seconds
  return `${amount} ${amount === 1 ? unit.singular : unit.plural}`
}
