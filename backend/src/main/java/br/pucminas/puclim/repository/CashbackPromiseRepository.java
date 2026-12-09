package br.pucminas.puclim.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.pucminas.puclim.entity.CashbackPromise;

public interface CashbackPromiseRepository extends JpaRepository<CashbackPromise, String> {
    @Modifying
    @Query("update CashbackPromise p set p.confirmedAt = :confirmedAt "
            + "where p.coupon.id = :couponId and p.status = 'PENDENTE' and p.confirmedAt is null")
    int confirmPending(@Param("couponId") String couponId, @Param("confirmedAt") java.time.Instant confirmedAt);

    @Modifying
    @Query("update CashbackPromise p set p.status = 'INVALIDADO', p.invalidatedAt = :invalidatedAt "
            + "where p.coupon.id = :couponId and p.status = 'PENDENTE'")
    int invalidatePending(@Param("couponId") String couponId, @Param("invalidatedAt") java.time.Instant invalidatedAt);
}
