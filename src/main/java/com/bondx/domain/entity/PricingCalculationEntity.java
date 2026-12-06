package com.bondx.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "pricing_calculations")
public class PricingCalculationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bond_id", nullable = false)
    private BondEntity bond;

    @Column(name = "settlement_date", nullable = false)
    private LocalDate settlementDate;

    @Column(name = "input_yield", precision = 14, scale = 10)
    private BigDecimal inputYield;

    @Column(name = "input_clean_price", precision = 20, scale = 6)
    private BigDecimal inputCleanPrice;

    @Column(name = "clean_price", nullable = false, precision = 20, scale = 6)
    private BigDecimal cleanPrice;

    @Column(name = "dirty_price", nullable = false, precision = 20, scale = 6)
    private BigDecimal dirtyPrice;

    @Column(name = "accrued_interest", nullable = false, precision = 20, scale = 6)
    private BigDecimal accruedInterest;

    @Column(name = "present_value", nullable = false, precision = 20, scale = 6)
    private BigDecimal presentValue;

    @Column(name = "ytm", nullable = false, precision = 14, scale = 10)
    private BigDecimal ytm;

    @Column(name = "macaulay_duration", nullable = false, precision = 16, scale = 8)
    private BigDecimal macaulayDuration;

    @Column(name = "modified_duration", nullable = false, precision = 16, scale = 8)
    private BigDecimal modifiedDuration;

    @Column(name = "convexity", nullable = false, precision = 18, scale = 8)
    private BigDecimal convexity;

    @Column(name = "dv01", nullable = false, precision = 20, scale = 8)
    private BigDecimal dv01;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "market_observation_id")
    private MarketObservationEntity marketObservation;

    @Column(name = "calculated_at", nullable = false, updatable = false)
    private Instant calculatedAt;

    @PrePersist
    void onCreate() {
        this.calculatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public BondEntity getBond() { return bond; }
    public void setBond(BondEntity bond) { this.bond = bond; }
    public LocalDate getSettlementDate() { return settlementDate; }
    public void setSettlementDate(LocalDate settlementDate) { this.settlementDate = settlementDate; }
    public BigDecimal getInputYield() { return inputYield; }
    public void setInputYield(BigDecimal inputYield) { this.inputYield = inputYield; }
    public BigDecimal getInputCleanPrice() { return inputCleanPrice; }
    public void setInputCleanPrice(BigDecimal inputCleanPrice) { this.inputCleanPrice = inputCleanPrice; }
    public BigDecimal getCleanPrice() { return cleanPrice; }
    public void setCleanPrice(BigDecimal cleanPrice) { this.cleanPrice = cleanPrice; }
    public BigDecimal getDirtyPrice() { return dirtyPrice; }
    public void setDirtyPrice(BigDecimal dirtyPrice) { this.dirtyPrice = dirtyPrice; }
    public BigDecimal getAccruedInterest() { return accruedInterest; }
    public void setAccruedInterest(BigDecimal accruedInterest) { this.accruedInterest = accruedInterest; }
    public BigDecimal getPresentValue() { return presentValue; }
    public void setPresentValue(BigDecimal presentValue) { this.presentValue = presentValue; }
    public BigDecimal getYtm() { return ytm; }
    public void setYtm(BigDecimal ytm) { this.ytm = ytm; }
    public BigDecimal getMacaulayDuration() { return macaulayDuration; }
    public void setMacaulayDuration(BigDecimal macaulayDuration) { this.macaulayDuration = macaulayDuration; }
    public BigDecimal getModifiedDuration() { return modifiedDuration; }
    public void setModifiedDuration(BigDecimal modifiedDuration) { this.modifiedDuration = modifiedDuration; }
    public BigDecimal getConvexity() { return convexity; }
    public void setConvexity(BigDecimal convexity) { this.convexity = convexity; }
    public BigDecimal getDv01() { return dv01; }
    public void setDv01(BigDecimal dv01) { this.dv01 = dv01; }
    public MarketObservationEntity getMarketObservation() { return marketObservation; }
    public void setMarketObservation(MarketObservationEntity marketObservation) { this.marketObservation = marketObservation; }
    public Instant getCalculatedAt() { return calculatedAt; }
}
