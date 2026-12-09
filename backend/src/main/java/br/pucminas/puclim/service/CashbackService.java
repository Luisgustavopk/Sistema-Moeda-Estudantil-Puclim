package br.pucminas.puclim.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.pucminas.puclim.benefit.AdditionalBenefitConfig;
import br.pucminas.puclim.benefit.BenefitSnapshot;
import br.pucminas.puclim.entity.CashbackPromise;
import br.pucminas.puclim.entity.Coupon;
import br.pucminas.puclim.repository.CashbackPromiseRepository;

@Service
@Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
public class CashbackService {
    private final CashbackPromiseRepository promises;

    public CashbackService(CashbackPromiseRepository promises) {
        this.promises = promises;
    }

    public void createPromises(Coupon coupon, BenefitSnapshot benefit, Instant now) {
        if (benefit.additionalBenefits() == null)
            return;
        var records = benefit.additionalBenefits().stream()
                .filter(grant -> grant.type() == AdditionalBenefitConfig.Type.CASHBACK)
                .map(grant -> {
                    CashbackPromise promise = new CashbackPromise();
                    promise.coupon = coupon;
                    promise.additionalKey = grant.key();
                    promise.amount = grant.value();
                    promise.description = grant.description();
                    promise.status = "PENDENTE";
                    promise.createdAt = now;
                    return promise;
                }).toList();
        promises.saveAll(records);
    }

    public void confirmUse(String couponId, Instant now) {
        promises.confirmPending(couponId, now);
    }

    public void invalidatePending(String couponId, Instant now) {
        promises.invalidatePending(couponId, now);
    }
}
