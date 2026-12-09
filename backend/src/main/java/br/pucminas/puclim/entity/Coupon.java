package br.pucminas.puclim.entity;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import br.pucminas.puclim.benefit.BenefitConverters;
import br.pucminas.puclim.benefit.BenefitSnapshot;
import br.pucminas.puclim.redemption.RedemptionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "coupons")
public class Coupon {
    @Id
    public String id = UUID.randomUUID().toString();
    @ManyToOne(optional = false)
    @JoinColumn(name = "advantage_id")
    public Advantage advantage;
    @ManyToOne(optional = false)
    @JoinColumn(name = "student_id")
    public Student student;
    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id")
    public Partner company;
    @Column(nullable = false, unique = true, length = 40)
    public String code = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
    @Column(nullable = false, length = 100)
    public String advantageName;
    @Column(nullable = false, length = 100)
    public String companyName;
    @Column(nullable = false, length = 100)
    public String studentName;
    public long cost;
    @Column(nullable = false)
    public Instant date;
    @Column(nullable = false, length = 20)
    public String status = RedemptionStatus.SOLICITADO.name();
    public Instant usedAt;
    public Instant expiresAt;
    public Instant closedAt;
    @Column(nullable = false)
    public boolean lifecycleManaged;
    @Convert(converter = BenefitConverters.Snapshot.class)
    @Column(columnDefinition = "TEXT")
    public BenefitSnapshot benefitSnapshot;
}
