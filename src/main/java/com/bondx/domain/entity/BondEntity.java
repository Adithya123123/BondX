package com.bondx.domain.entity;

import com.bondx.domain.enums.BondType;
import com.bondx.domain.enums.CouponFrequency;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "bonds")
public class BondEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "isin", nullable = false, unique = true, length = 12)
    private String isin;

    @Column(name = "issuer", nullable = false, length = 120)
    private String issuer;

    @Column(name = "bond_name", nullable = false, length = 150)
    private String bondName;

    @Enumerated(EnumType.STRING)
    @Column(name = "bond_type", nullable = false, length = 24)
    private BondType bondType;

    @Column(name = "face_value", nullable = false, precision = 20, scale = 6)
    private BigDecimal faceValue;

    @Column(name = "coupon_rate", nullable = false, precision = 12, scale = 8)
    private BigDecimal couponRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "coupon_frequency", nullable = false, length = 24)
    private CouponFrequency couponFrequency;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "first_coupon_date")
    private LocalDate firstCouponDate;

    @Column(name = "penultimate_coupon_date")
    private LocalDate penultimateCouponDate;

    @Column(name = "maturity_date", nullable = false)
    private LocalDate maturityDate;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "status", nullable = false, length = 24)
    private String status = "ACTIVE";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToOne(mappedBy = "bond", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private BondConventionEntity convention;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getIsin() { return isin; }
    public void setIsin(String isin) { this.isin = isin; }
    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public String getBondName() { return bondName; }
    public void setBondName(String bondName) { this.bondName = bondName; }
    public BondType getBondType() { return bondType; }
    public void setBondType(BondType bondType) { this.bondType = bondType; }
    public BigDecimal getFaceValue() { return faceValue; }
    public void setFaceValue(BigDecimal faceValue) { this.faceValue = faceValue; }
    public BigDecimal getCouponRate() { return couponRate; }
    public void setCouponRate(BigDecimal couponRate) { this.couponRate = couponRate; }
    public CouponFrequency getCouponFrequency() { return couponFrequency; }
    public void setCouponFrequency(CouponFrequency couponFrequency) { this.couponFrequency = couponFrequency; }
    public LocalDate getIssueDate() { return issueDate; }
    public void setIssueDate(LocalDate issueDate) { this.issueDate = issueDate; }
    public LocalDate getFirstCouponDate() { return firstCouponDate; }
    public void setFirstCouponDate(LocalDate firstCouponDate) { this.firstCouponDate = firstCouponDate; }
    public LocalDate getPenultimateCouponDate() { return penultimateCouponDate; }
    public void setPenultimateCouponDate(LocalDate penultimateCouponDate) { this.penultimateCouponDate = penultimateCouponDate; }
    public LocalDate getMaturityDate() { return maturityDate; }
    public void setMaturityDate(LocalDate maturityDate) { this.maturityDate = maturityDate; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public BondConventionEntity getConvention() { return convention; }
    public void setConvention(BondConventionEntity convention) {
        this.convention = convention;
        if (convention != null) {
            convention.setBond(this);
        }
    }
}
