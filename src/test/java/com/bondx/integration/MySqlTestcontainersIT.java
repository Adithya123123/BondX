package com.bondx.integration;

import com.bondx.repository.BondRepository;
import com.bondx.repository.MarketObservationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies Flyway migrations (V1 + V2), Hibernate schema validation, and sample seed data
 * against an authentic MySQL 8.4 LTS container when Docker is available.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class MySqlTestcontainersIT {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4.4")
            .withDatabaseName("bondx")
            .withUsername("bondx_test")
            .withPassword("bondx_test_pw");

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private BondRepository bondRepository;

    @Autowired
    private MarketObservationRepository marketObservationRepository;

    @Test
    void flywayMigratesAndSeedsSampleBondsAndMarketObservations() {
        assertTrue(bondRepository.count() >= 4);
        assertTrue(marketObservationRepository.count() >= 5);
    }
}
