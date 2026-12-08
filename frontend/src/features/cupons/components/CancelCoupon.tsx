import { useState } from 'react'
import type { Coupon } from '@/shared/types/domain'
import { Button } from '@/shared/components/ui/Button'
import { ErrorNotice } from '@/shared/components/ui/Feedback'
import { Modal } from '@/shared/components/ui/Modal'
import { useAction } from '@/shared/hooks/use-action'
import { useToast } from '@/shared/hooks/toast-context'
import { number } from '@/shared/utils/format'
import { cuponsApi } from '../api/cupons.api'

export function CancelCoupon({ coupon }: { coupon: Coupon }) {
  const [open, setOpen] = useState(false)
  const toast = useToast()
  const action = useAction(cuponsApi.cancel)

  function close() {
    setOpen(false)
    action.reset()
  }

  return (
    <>
      <Button variant="ghost" onClick={() => setOpen(true)}>
        Cancelar resgate
      </Button>
      {open && (
        <Modal
          title="Cancelar este resgate?"
          onClose={close}
          busy={action.isPending}
        >
          <p>
            O cupom de <strong>{coupon.advantageName}</strong> será invalidado.
            Você receberá {number(coupon.cost)} Pucoins de volta no saldo.
          </p>
          <ErrorNotice error={action.error} />
          <div className="form-actions">
            <Button
              variant="secondary"
              onClick={close}
              disabled={action.isPending}
            >
              Manter cupom
            </Button>
            <Button
              variant="danger"
              loading={action.isPending}
              onClick={async () => {
                try {
                  const canceled = await action.mutateAsync(coupon.code)
                  toast(
                    `Resgate cancelado. ${number(canceled.cost)} Pucoins devolvidos.`,
                  )
                  close()
                } catch {
                  // O erro da operação fica no diálogo.
                }
              }}
            >
              Confirmar cancelamento
            </Button>
          </div>
        </Modal>
      )}
    </>
  )
}
