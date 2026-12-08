import { CheckCircle2, Ticket } from 'lucide-react'
import { useQuery } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { Link } from 'react-router'
import type {
  Advantage,
  Coupon,
  RedemptionPreview,
  RedemptionQuote,
} from '@/shared/types/domain'
import { useAuth } from '@/features/auth/hooks/auth-context'
import { BenefitConditions } from '@/features/cupons/components/BenefitConditions'
import { CouponStatusDetails } from '@/features/cupons/components/CouponStatusDetails'
import { formatValidity } from '@/features/cupons/coupon-status'
import { vantagensApi } from '../api/vantagens.api'
import { AdvantagePhoto } from './AdvantageCard'
import { Modal } from '@/shared/components/ui/Modal'
import { Button } from '@/shared/components/ui/Button'
import { ErrorNotice, QueryState } from '@/shared/components/ui/Feedback'
import { Coin } from '@/shared/components/ui/Brand'
import { number } from '@/shared/utils/format'
import { useAction } from '@/shared/hooks/use-action'
import { DATA_MODE } from '@/shared/lib/http'
import { ApiError } from '@/shared/lib/errors'
import {
  primeConfirmation,
  celebrateSuccess,
} from '@/shared/lib/confirmation-sound'

export function RedeemDialog({
  advantage,
  onClose,
}: {
  advantage: Advantage
  onClose: () => void
}) {
  const { user } = useAuth()
  const [confirmation, setConfirmation] = useState<RedemptionPreview | null>(
    null,
  )
  const [coupon, setCoupon] = useState<Coupon | null>(null)
  const submitting = useRef(false)
  const [requestKey] = useState(() => crypto.randomUUID())
  const preview = useQuery({
    queryKey: ['redemption-preview', user?.id, advantage.id],
    queryFn: () => vantagensApi.preview(advantage.id),
    enabled: !coupon,
    refetchOnMount: 'always',
    refetchOnWindowFocus: false,
    retry: false,
  })
  const action = useAction((quote: RedemptionQuote) =>
    vantagensApi.redeem(advantage.id, requestKey, quote),
  )
  const displayed = confirmation ?? preview.data
  const cost = displayed?.benefit.cost ?? advantage.cost
  const missing = displayed ? Math.max(0, cost - displayed.balance) : 0
  const canContinue = displayed?.eligible && missing === 0

  const submit = async () => {
    if (!confirmation || submitting.current) return
    submitting.current = true
    primeConfirmation()
    try {
      const confirmed = await action.mutateAsync({
        version: confirmation.benefit.version,
        cost: confirmation.benefit.cost,
      })
      setCoupon(confirmed)
      celebrateSuccess('redemption', confirmed.id)
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        setConfirmation(null)
        void preview.refetch()
      }
    } finally {
      submitting.current = false
    }
  }

  return (
    <Modal
      title={
        coupon
          ? 'Sua conquista virou vantagem!'
          : confirmation
            ? 'Vamos confirmar seu resgate?'
            : advantage.name
      }
      onClose={onClose}
      busy={action.isPending}
    >
      {coupon ? (
        <>
          <div className="check-hero">
            <span className="check-icon">
              <CheckCircle2 size={34} />
            </span>
            <h3>{coupon.advantageName}</h3>
            <p>Apresente este código na {coupon.companyName}.</p>
          </div>
          <div className="coupon-code" style={{ textAlign: 'center' }}>
            {coupon.code}
          </div>
          <BenefitConditions benefit={coupon.benefit} />
          {coupon.expiresAt && <CouponStatusDetails coupon={coupon} />}
          <p className="notice notice-info">
            {DATA_MODE === 'demo'
              ? 'Cupom salvo. As notificações do aluno e do parceiro foram simuladas, sem envio de e-mail real.'
              : 'Cupom salvo. O sistema processará as notificações para você e para o parceiro.'}
          </p>
          <div className="form-actions">
            <Link
              to="/aluno/cupons"
              onClick={onClose}
              className="button button-primary"
            >
              <Ticket size={18} /> Ver meus cupons
            </Link>
          </div>
        </>
      ) : (
        <>
          {confirmation ? (
            <>
              <p className="muted">
                Você está resgatando <strong>{advantage.name}</strong>,
                oferecida por {advantage.companyName}.
              </p>
              <div className="summary-box">
                <div className="summary-line">
                  <span>Seu saldo atual</span>
                  <strong>{number(confirmation.balance)} Pucoins</strong>
                </div>
                <div className="summary-line">
                  <span>Custo do resgate</span>
                  <strong className="negative">−{number(cost)} Pucoins</strong>
                </div>
                <div className="summary-line">
                  <span>Saldo após o resgate</span>
                  <strong>{number(confirmation.balance - cost)} Pucoins</strong>
                </div>
              </div>
              <p className="small muted">
                Um cupom com código único ficará disponível na sua conta para
                uso presencial.
              </p>
            </>
          ) : (
            <>
              <AdvantagePhoto
                src={advantage.photo}
                alt={advantage.name}
                className="detail-image"
              />
              <span className="badge badge-gold">{advantage.category}</span>
              <p className="detail-description">{advantage.description}</p>
              <p className="small muted">
                Oferecida por <strong>{advantage.companyName}</strong>
              </p>
              {displayed?.eligible && (
                <p className="price" style={{ marginTop: 14 }}>
                  <Coin />
                  {number(cost)} Pucoins
                </p>
              )}
              <QueryState
                loading={preview.isFetching}
                error={preview.error}
                retry={preview.refetch}
              />
            </>
          )}
          {displayed?.eligible && (
            <BenefitConditions benefit={displayed.benefit} />
          )}
          {!!displayed?.validitySeconds && (
            <p className="small muted">
              Válido por {formatValidity(displayed.validitySeconds)} após o
              resgate.
            </p>
          )}
          <ErrorNotice error={action.error} />
          {displayed && !displayed.eligible && (
            <p className="notice notice-info" role="status">
              Você ainda não atingiu o mérito exigido para este resgate.
            </p>
          )}
          {displayed?.eligible && missing > 0 && (
            <p className="notice notice-info" role="status">
              Você precisa de mais {number(missing)} Pucoins para resgatar esta
              vantagem.
            </p>
          )}
          <div className="form-actions">
            <Button
              variant="secondary"
              disabled={action.isPending}
              onClick={confirmation ? () => setConfirmation(null) : onClose}
            >
              {confirmation ? 'Voltar' : 'Agora não'}
            </Button>
            <Button
              disabled={
                !canContinue ||
                (!confirmation && (preview.isFetching || !!preview.error))
              }
              loading={action.isPending}
              onClick={
                confirmation
                  ? submit
                  : () => setConfirmation(preview.data ?? null)
              }
            >
              {confirmation ? 'Confirmar resgate' : 'Quero resgatar'}
            </Button>
          </div>
        </>
      )}
    </Modal>
  )
}
