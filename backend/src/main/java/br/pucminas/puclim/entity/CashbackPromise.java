package br.pucminas.puclim.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "cashback_promises", uniqueConstraints = @UniqueConstraint(
        name = "uk_cashback_coupon_additional", columnNames = { "coupon_id", "additional_key" }))
public class CashbackPromise {
    @Id
    public String id = UUID.randomUUID().toString();

    @ManyToOne(optional = false)
    @JoinColumn(name = "coupon_id")
    public Coupon coupon;

    @Column(name = "additional_key", nullable = false, length = 80)
    public String additionalKey;

    @Column(nullable = false)
    public long amount;

    @Column(nullable = false, length = 255)
    public String description;

    @Column(nullable = false, length = 20)
    public String status = "PENDENTE";

    @Column(nullable = false)
    public Instant createdAt;
    public Instant confirmedAt;
    public Instant invalidatedAt;
}
