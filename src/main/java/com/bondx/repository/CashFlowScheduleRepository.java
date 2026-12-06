package com.bondx.repository;

import com.bondx.domain.entity.CashFlowScheduleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CashFlowScheduleRepository extends JpaRepository<CashFlowScheduleEntity, Long> {
    List<CashFlowScheduleEntity> findByBondIdOrderBySequenceNumberAsc(Long bondId);
    void deleteByBondId(Long bondId);
}
