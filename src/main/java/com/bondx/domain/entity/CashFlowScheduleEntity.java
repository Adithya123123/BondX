package com.bondx.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "cash_flow_schedules")
public class CashFlowScheduleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bond_id", nullable = false)
    private BondEntity bond;

    @Column(name = "sequence_number", nullable = false)
    private int sequenceNumber;

    @Column(name = "accrual_start_date", nullable = false)
    private LocalDate accrualStartDate;

    @Column(name = "accrual_end_date", nullable = false)
    private LocalDate accrualEndDate;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "day_count_fraction", nullable = false, precision = 16, scale = 10)
    private BigDecimal dayCountFraction;

    @Column(name = "coupon_amount", nullable = false, precision = 20, scale = 6)
    private BigDecimal couponAmount;

    @Column(name = "principal_amount", nullable = false, precision = 20, scale = 6)
    private BigDecimal principalAmount;

    @Column(name = "total_amount", nullable = false, precision = 20, scale = 6)
    private BigDecimal totalAmount;

    @Column(name = "is_stub", nullable = false)
    private boolean stub;

    public Long getId() { return id; }
    public BondEntity getBond() { return bond; }
    public void setBond(BondEntity bond) { this.bond = bond; }
    public int getSequenceNumber() { return sequenceNumber; }
    public void setSequenceNumber(int sequenceNumber) { this.sequenceNumber = sequenceNumber; }
    public LocalDate getAccrualStartDate() { return accrualStartDate; }
    public void setAccrualStartDate(LocalDate accrualStartDate) { this.accrualStartDate = accrualStartDate; }
    public LocalDate getAccrualEndDate() { return accrualEndDate; }
    public void setAccrualEndDate(LocalDate accrualEndDate) { this.accrualEndDate = accrualEndDate; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate paymentDate) { this.paymentDate = paymentDate; }
    public BigDecimal getDayCountFraction() { return dayCountFraction; }
    public void setDayCountFraction(BigDecimal dayCountFraction) { this.dayCountFraction = dayCountFraction; }
    public BigDecimal getCouponAmount() { return couponAmount; }
    public void setCouponAmount(BigDecimal couponAmount) { this.couponAmount = couponAmount; }
    public BigDecimal getPrincipalAmount() { return principalAmount; }
    public void setPrincipalAmount(BigDecimal principalAmount) { this.principalAmount = principalAmount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public boolean isStub() { return stub; }
    public void setStub(boolean stub) { this.stub = stub; }
}
