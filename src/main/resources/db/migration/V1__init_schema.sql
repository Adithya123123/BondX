-- BondX MySQL 8.4 LTS Schema
-- All monetary, rate, duration, convexity, and day-count values use fixed-point DECIMAL columns.

CREATE TABLE bonds (
    id BIGINT NOT NULL AUTO_INCREMENT,
    isin VARCHAR(12) NOT NULL,
    issuer VARCHAR(120) NOT NULL,
    bond_name VARCHAR(150) NOT NULL,
    bond_type VARCHAR(24) NOT NULL,
    face_value DECIMAL(20, 6) NOT NULL,
    coupon_rate DECIMAL(12, 8) NOT NULL,
    coupon_frequency VARCHAR(24) NOT NULL,
    issue_date DATE NOT NULL,
    first_coupon_date DATE NULL,
    penultimate_coupon_date DATE NULL,
    maturity_date DATE NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_bonds PRIMARY KEY (id),
    CONSTRAINT uk_bonds_isin UNIQUE (isin),
    CONSTRAINT chk_bonds_face_value CHECK (face_value > 0),
    CONSTRAINT chk_bonds_coupon_rate CHECK (coupon_rate >= 0),
    CONSTRAINT chk_bonds_dates CHECK (maturity_date > issue_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_bonds_status_maturity ON bonds (status, maturity_date);

CREATE TABLE bond_conventions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    bond_id BIGINT NOT NULL,
    day_count_convention VARCHAR(32) NOT NULL,
    business_day_convention VARCHAR(32) NOT NULL,
    yield_compounding VARCHAR(24) NOT NULL,
    rounding_mode VARCHAR(24) NOT NULL,
    price_scale INT NOT NULL DEFAULT 6,
    stub_type VARCHAR(24) NOT NULL DEFAULT 'NONE',
    CONSTRAINT pk_bond_conventions PRIMARY KEY (id),
    CONSTRAINT uk_bond_conventions_bond UNIQUE (bond_id),
    CONSTRAINT fk_conventions_bond FOREIGN KEY (bond_id) REFERENCES bonds (id) ON DELETE CASCADE,
    CONSTRAINT chk_conventions_scale CHECK (price_scale BETWEEN 2 AND 10)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE market_observations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    instrument_code VARCHAR(32) NOT NULL,
    quote_type VARCHAR(32) NOT NULL,
    quote_value DECIMAL(20, 8) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    observed_at TIMESTAMP(6) NOT NULL,
    source_name VARCHAR(64) NOT NULL,
    is_simulated BOOLEAN NOT NULL DEFAULT TRUE,
    notes VARCHAR(255) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_market_observations PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_mkt_obs_lookup ON market_observations (instrument_code, quote_type, observed_at DESC);

CREATE TABLE pricing_calculations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    bond_id BIGINT NOT NULL,
    settlement_date DATE NOT NULL,
    input_yield DECIMAL(14, 10) NULL,
    input_clean_price DECIMAL(20, 6) NULL,
    clean_price DECIMAL(20, 6) NOT NULL,
    dirty_price DECIMAL(20, 6) NOT NULL,
    accrued_interest DECIMAL(20, 6) NOT NULL,
    present_value DECIMAL(20, 6) NOT NULL,
    ytm DECIMAL(14, 10) NOT NULL,
    macaulay_duration DECIMAL(16, 8) NOT NULL,
    modified_duration DECIMAL(16, 8) NOT NULL,
    convexity DECIMAL(18, 8) NOT NULL,
    dv01 DECIMAL(20, 8) NOT NULL,
    market_observation_id BIGINT NULL,
    calculated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_pricing_calculations PRIMARY KEY (id),
    CONSTRAINT fk_pricing_bond FOREIGN KEY (bond_id) REFERENCES bonds (id) ON DELETE CASCADE,
    CONSTRAINT fk_pricing_mkt_obs FOREIGN KEY (market_observation_id) REFERENCES market_observations (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_pricing_bond_time ON pricing_calculations (bond_id, calculated_at DESC);

CREATE TABLE cash_flow_schedules (
    id BIGINT NOT NULL AUTO_INCREMENT,
    bond_id BIGINT NOT NULL,
    sequence_number INT NOT NULL,
    accrual_start_date DATE NOT NULL,
    accrual_end_date DATE NOT NULL,
    payment_date DATE NOT NULL,
    day_count_fraction DECIMAL(16, 10) NOT NULL,
    coupon_amount DECIMAL(20, 6) NOT NULL,
    principal_amount DECIMAL(20, 6) NOT NULL,
    total_amount DECIMAL(20, 6) NOT NULL,
    is_stub BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_cash_flow_schedules PRIMARY KEY (id),
    CONSTRAINT uk_cf_bond_seq UNIQUE (bond_id, sequence_number),
    CONSTRAINT fk_cf_bond FOREIGN KEY (bond_id) REFERENCES bonds (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_cf_payment_date ON cash_flow_schedules (bond_id, payment_date);
