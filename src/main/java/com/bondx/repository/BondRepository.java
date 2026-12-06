package com.bondx.repository;

import com.bondx.domain.entity.BondEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BondRepository extends JpaRepository<BondEntity, Long> {
    Optional<BondEntity> findByIsin(String isin);
    boolean existsByIsin(String isin);
}
