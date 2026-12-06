package com.bondx.repository;

import com.bondx.domain.entity.PricingCalculationEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PricingCalculationRepository extends JpaRepository<PricingCalculationEntity, Long> {
    List<PricingCalculationEntity> findByBondIdOrderByCalculatedAtDesc(Long bondId, Pageable pageable);
    List<PricingCalculationEntity> findAllByOrderByCalculatedAtDesc(Pageable pageable);
}
