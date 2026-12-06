package com.bondx.service;

import com.bondx.domain.entity.BondConventionEntity;
import com.bondx.domain.entity.BondEntity;
import com.bondx.domain.entity.CashFlowScheduleEntity;
import com.bondx.domain.enums.StubType;
import com.bondx.dto.BondConventionDto;
import com.bondx.dto.BondResponse;
import com.bondx.dto.CreateBondRequest;
import com.bondx.dto.UpdateBondRequest;
import com.bondx.engine.cashflow.CashFlowScheduleGenerator;
import com.bondx.engine.model.BondSpec;
import com.bondx.engine.model.ScheduleCashFlow;
import com.bondx.exception.DuplicateResourceException;
import com.bondx.exception.InvalidFinancialInputException;
import com.bondx.exception.ResourceNotFoundException;
import com.bondx.repository.BondRepository;
import com.bondx.repository.CashFlowScheduleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class BondService {

    private static final Logger log = LoggerFactory.getLogger(BondService.class);

    private final BondRepository bondRepository;
    private final CashFlowScheduleRepository cashFlowScheduleRepository;
    private final CashFlowScheduleGenerator scheduleGenerator;

    public BondService(
            BondRepository bondRepository,
            CashFlowScheduleRepository cashFlowScheduleRepository,
            CashFlowScheduleGenerator scheduleGenerator
    ) {
        this.bondRepository = bondRepository;
        this.cashFlowScheduleRepository = cashFlowScheduleRepository;
        this.scheduleGenerator = scheduleGenerator;
    }

    @Transactional
    public BondResponse createBond(CreateBondRequest request) {
        String normalizedIsin = request.isin().trim().toUpperCase();
        if (bondRepository.existsByIsin(normalizedIsin)) {
            throw new DuplicateResourceException("Bond with ISIN " + normalizedIsin + " already exists");
        }

        BondConventionDto convDto = request.conventions() != null
                ? request.conventions()
                : BondConventionDto.defaults();

        // Validate financial specification invariants before persistence.
        BondSpec spec = toSpec(normalizedIsin, request, convDto);

        BondEntity entity = new BondEntity();
        entity.setIsin(normalizedIsin);
        entity.setIssuer(request.issuer().trim());
        entity.setBondName(request.bondName().trim());
        entity.setBondType(request.bondType());
        entity.setFaceValue(request.faceValue());
        entity.setCouponRate(request.couponRate());
        entity.setCouponFrequency(request.couponFrequency());
        entity.setIssueDate(request.issueDate());
        entity.setFirstCouponDate(request.firstCouponDate());
        entity.setPenultimateCouponDate(request.penultimateCouponDate());
        entity.setMaturityDate(request.maturityDate());
        entity.setCurrency(request.currency() == null ? "INR" : request.currency().trim().toUpperCase());
        entity.setStatus("ACTIVE");

        BondConventionEntity convEntity = new BondConventionEntity();
        convEntity.setDayCountConvention(convDto.dayCountConvention());
        convEntity.setBusinessDayConvention(convDto.businessDayConvention());
        convEntity.setYieldCompounding(convDto.yieldCompounding());
        convEntity.setRoundingMode(convDto.roundingMode());
        convEntity.setPriceScale(convDto.priceScale() != null ? convDto.priceScale() : 6);
        convEntity.setStubType(convDto.stubType() != null ? convDto.stubType() : StubType.NONE);
        entity.setConvention(convEntity);

        BondEntity saved = bondRepository.save(entity);
        persistSchedule(saved, scheduleGenerator.generate(spec));
        log.info("Created bond id={} isin={} type={} freq={}",
                saved.getId(), saved.getIsin(), saved.getBondType(), saved.getCouponFrequency());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<BondResponse> listBonds() {
        return bondRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BondResponse getBond(Long id) {
        return toResponse(loadBondEntity(id));
    }

    @Transactional(readOnly = true)
    public BondResponse getBondByIsin(String isin) {
        BondEntity entity = bondRepository.findByIsin(isin.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Bond not found for ISIN: " + isin));
        return toResponse(entity);
    }

    @Transactional
    public BondResponse updateBond(Long id, UpdateBondRequest request) {
        BondEntity entity = loadBondEntity(id);
        entity.setIssuer(request.issuer().trim());
        entity.setBondName(request.bondName().trim());
        entity.setStatus(request.status().trim().toUpperCase());

        if (request.conventions() != null) {
            BondConventionEntity conv = entity.getConvention();
            if (conv == null) {
                conv = new BondConventionEntity();
                entity.setConvention(conv);
            }
            conv.setDayCountConvention(request.conventions().dayCountConvention());
            conv.setBusinessDayConvention(request.conventions().businessDayConvention());
            conv.setYieldCompounding(request.conventions().yieldCompounding());
            conv.setRoundingMode(request.conventions().roundingMode());
            if (request.conventions().priceScale() != null) {
                conv.setPriceScale(request.conventions().priceScale());
            }
            if (request.conventions().stubType() != null) {
                conv.setStubType(request.conventions().stubType());
            }
        }

        BondEntity updated = bondRepository.save(entity);
        cashFlowScheduleRepository.deleteByBondId(updated.getId());
        cashFlowScheduleRepository.flush();
        persistSchedule(updated, scheduleGenerator.generate(toSpec(updated)));

        log.info("Updated bond id={} isin={}", updated.getId(), updated.getIsin());
        return toResponse(updated);
    }

    @Transactional(readOnly = true)
    public List<ScheduleCashFlow> getCashFlowSchedule(Long bondId, List<LocalDate> holidays) {
        BondEntity entity = loadBondEntity(bondId);
        Set<LocalDate> holidaySet = holidays == null ? Collections.emptySet() : new HashSet<>(holidays);
        return scheduleGenerator.generate(toSpec(entity), holidaySet);
    }

    @Transactional(readOnly = true)
    public BondEntity loadBondEntity(Long id) {
        return bondRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bond not found with id: " + id));
    }

    public BondSpec resolveBondSpec(Long bondId, CreateBondRequest inlineBond) {
        if (bondId != null) {
            return toSpec(loadBondEntity(bondId));
        }
        if (inlineBond != null) {
            BondConventionDto conv = inlineBond.conventions() != null
                    ? inlineBond.conventions()
                    : BondConventionDto.defaults();
            return toSpec(inlineBond.isin().trim().toUpperCase(), inlineBond, conv);
        }
        throw new InvalidFinancialInputException("Either bondId or inlineBond specification must be provided");
    }

    public BondSpec toSpec(BondEntity entity) {
        BondConventionEntity conv = entity.getConvention();
        BondConventionDto convDto = conv != null
                ? new BondConventionDto(
                        conv.getDayCountConvention(),
                        conv.getBusinessDayConvention(),
                        conv.getYieldCompounding(),
                        conv.getRoundingMode(),
                        conv.getPriceScale(),
                        conv.getStubType())
                : BondConventionDto.defaults();

        return new BondSpec(
                entity.getIsin(),
                entity.getBondType(),
                entity.getFaceValue(),
                entity.getCouponRate(),
                entity.getCouponFrequency(),
                entity.getIssueDate(),
                entity.getFirstCouponDate(),
                entity.getPenultimateCouponDate(),
                entity.getMaturityDate(),
                convDto.dayCountConvention(),
                convDto.businessDayConvention(),
                convDto.yieldCompounding(),
                convDto.roundingMode(),
                convDto.priceScale() != null ? convDto.priceScale() : 6,
                convDto.stubType() != null ? convDto.stubType() : StubType.NONE
        );
    }

    public BondSpec toSpec(String isin, CreateBondRequest req, BondConventionDto conv) {
        return new BondSpec(
                isin,
                req.bondType(),
                req.faceValue(),
                req.couponRate(),
                req.couponFrequency(),
                req.issueDate(),
                req.firstCouponDate(),
                req.penultimateCouponDate(),
                req.maturityDate(),
                conv.dayCountConvention(),
                conv.businessDayConvention(),
                conv.yieldCompounding(),
                conv.roundingMode(),
                conv.priceScale() != null ? conv.priceScale() : 6,
                conv.stubType() != null ? conv.stubType() : StubType.NONE
        );
    }

    private void persistSchedule(BondEntity bond, List<ScheduleCashFlow> schedule) {
        List<CashFlowScheduleEntity> rows = schedule.stream().map(cf -> {
            CashFlowScheduleEntity row = new CashFlowScheduleEntity();
            row.setBond(bond);
            row.setSequenceNumber(cf.sequenceNumber());
            row.setAccrualStartDate(cf.accrualStartDate());
            row.setAccrualEndDate(cf.accrualEndDate());
            row.setPaymentDate(cf.paymentDate());
            row.setDayCountFraction(cf.dayCountFraction());
            row.setCouponAmount(cf.couponAmount());
            row.setPrincipalAmount(cf.principalAmount());
            row.setTotalAmount(cf.totalAmount());
            row.setStub(cf.stub());
            return row;
        }).toList();
        cashFlowScheduleRepository.saveAll(rows);
    }

    private BondResponse toResponse(BondEntity e) {
        BondConventionEntity c = e.getConvention();
        BondConventionDto convDto = c != null
                ? new BondConventionDto(
                        c.getDayCountConvention(),
                        c.getBusinessDayConvention(),
                        c.getYieldCompounding(),
                        c.getRoundingMode(),
                        c.getPriceScale(),
                        c.getStubType())
                : BondConventionDto.defaults();
        return new BondResponse(
                e.getId(),
                e.getIsin(),
                e.getIssuer(),
                e.getBondName(),
                e.getBondType(),
                e.getFaceValue(),
                e.getCouponRate(),
                e.getCouponFrequency(),
                e.getIssueDate(),
                e.getFirstCouponDate(),
                e.getPenultimateCouponDate(),
                e.getMaturityDate(),
                e.getCurrency(),
                e.getStatus(),
                convDto,
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
