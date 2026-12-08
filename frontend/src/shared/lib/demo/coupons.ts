import type { Coupon } from '@/shared/types/domain'
import { ApiError } from '../errors'

export function effectiveCoupon(coupon: Coupon, now = Date.now()): Coupon {
  if (
    coupon.status === 'VALIDO' &&
    coupon.expiresAt &&
    Date.parse(coupon.expiresAt) <= now
  )
    return { ...coupon, status: 'EXPIRADO' }
  return coupon
}

export function requireValidCoupon(coupon: Coupon) {
  if (effectiveCoupon(coupon).status !== 'VALIDO')
    throw new ApiError('O cupom não está disponível para esta ação.', 409)
}
