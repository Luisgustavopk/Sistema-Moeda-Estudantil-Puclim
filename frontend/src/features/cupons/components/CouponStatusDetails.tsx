import type { Coupon } from '@/shared/types/domain'
import { dateTime, number } from '@/shared/utils/format'

export function CouponStatusDetails({
  coupon,
  student = false,
}: {
  coupon: Coupon
  student?: boolean
}) {
  let detail: string | undefined
  switch (coupon.status) {
    case 'VALIDO':
      if (student)
        detail = 'Apresente o QR Code ou este código no atendimento presencial.'
      break
    case 'UTILIZADO':
      detail = `Utilizado em ${dateTime(coupon.usedAt || coupon.date)}.`
      break
    case 'DOADO':
      detail = 'Doado definitivamente a uma instituição beneficiária.'
      break
    case 'CANCELADO':
      detail = student
        ? `${number(coupon.cost)} Pucoins devolvidos ao saldo.`
        : 'O aluno cancelou este resgate.'
      break
    case 'EXPIRADO':
      detail = 'O prazo de utilização venceu.'
      break
  }
  return (
    <>
      {coupon.expiresAt && (
        <p className="small muted">Validade até {dateTime(coupon.expiresAt)}</p>
      )}
      {detail && <p className="small muted">{detail}</p>}
    </>
  )
}
