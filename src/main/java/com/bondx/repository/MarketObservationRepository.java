package com.bondx.repository;

import com.bondx.domain.entity.MarketObservationEntity;
import com.bondx.domain.enums.QuoteType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface MarketObservationRepository extends JpaRepository<MarketObservationEntity, Long> {

    Optional<MarketObservationEntity> findFirstByInstrumentCodeAndQuoteTypeOrderByObservedAtDesc(
            String instrumentCode, QuoteType quoteType);

    List<MarketObservationEntity> findByInstrumentCodeOrderByObservedAtDesc(String instrumentCode);

    @Query("""
            SELECT m FROM MarketObservationEntity m
            WHERE m.id IN (
                SELECT MAX(m2.id) FROM MarketObservationEntity m2
                GROUP BY m2.instrumentCode, m2.quoteType
            )
            ORDER BY m.instrumentCode ASC, m.quoteType ASC
            """)
    List<MarketObservationEntity> findLatestPerInstrumentAndQuoteType();
}
