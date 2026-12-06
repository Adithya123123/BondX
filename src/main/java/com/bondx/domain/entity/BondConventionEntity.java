package com.bondx.domain.entity;

import com.bondx.domain.enums.BusinessDayConvention;
import com.bondx.domain.enums.DayCountConvention;
import com.bondx.domain.enums.StubType;
import com.bondx.domain.enums.YieldCompounding;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.math.RoundingMode;

@Entity
@Table(name = "bond_conventions")
public class BondConventionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bond_id", nullable = false, unique = true)
    private BondEntity bond;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_count_convention", nullable = false, length = 32)
    private DayCountConvention dayCountConvention;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_day_convention", nullable = false, length = 32)
    private BusinessDayConvention businessDayConvention;

    @Enumerated(EnumType.STRING)
    @Column(name = "yield_compounding", nullable = false, length = 24)
    private YieldCompounding yieldCompounding;

    @Enumerated(EnumType.STRING)
    @Column(name = "rounding_mode", nullable = false, length = 24)
    private RoundingMode roundingMode;

    @Column(name = "price_scale", nullable = false)
    private int priceScale = 6;

    @Enumerated(EnumType.STRING)
    @Column(name = "stub_type", nullable = false, length = 24)
    private StubType stubType = StubType.NONE;

    public Long getId() { return id; }
    public BondEntity getBond() { return bond; }
    public void setBond(BondEntity bond) { this.bond = bond; }
    public DayCountConvention getDayCountConvention() { return dayCountConvention; }
    public void setDayCountConvention(DayCountConvention dayCountConvention) { this.dayCountConvention = dayCountConvention; }
    public BusinessDayConvention getBusinessDayConvention() { return businessDayConvention; }
    public void setBusinessDayConvention(BusinessDayConvention businessDayConvention) { this.businessDayConvention = businessDayConvention; }
    public YieldCompounding getYieldCompounding() { return yieldCompounding; }
    public void setYieldCompounding(YieldCompounding yieldCompounding) { this.yieldCompounding = yieldCompounding; }
    public RoundingMode getRoundingMode() { return roundingMode; }
    public void setRoundingMode(RoundingMode roundingMode) { this.roundingMode = roundingMode; }
    public int getPriceScale() { return priceScale; }
    public void setPriceScale(int priceScale) { this.priceScale = priceScale; }
    public StubType getStubType() { return stubType; }
    public void setStubType(StubType stubType) { this.stubType = stubType; }
}
