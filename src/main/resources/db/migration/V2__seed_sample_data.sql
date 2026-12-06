-- Clearly labeled SIMULATED SAMPLE bonds, conventions, and market observations for evaluation.
-- None of these quotes represent live market feeds.

INSERT INTO bonds (
    isin, issuer, bond_name, bond_type, face_value, coupon_rate, coupon_frequency,
    issue_date, first_coupon_date, penultimate_coupon_date, maturity_date, currency, status
) VALUES
    ('IN0020250011', 'Simulated Sovereign Treasury', '7.18% Sim Gov Bond 2033', 'FIXED_RATE',
     1000.000000, 0.07180000, 'SEMIANNUAL', '2023-08-14', NULL, NULL, '2033-08-14', 'INR', 'ACTIVE'),
    ('INE001A07019', 'Simulated Prime Corp Ltd', '8.45% Sim Corp NCD 2029', 'FIXED_RATE',
     1000.000000, 0.08450000, 'QUARTERLY', '2024-03-15', '2024-06-15', NULL, '2029-03-15', 'INR', 'ACTIVE'),
    ('INE002B08025', 'Simulated Infra Finance', '0.00% Sim Zero-Coupon 2028', 'ZERO_COUPON',
     1000.000000, 0.00000000, 'ZERO_COUPON', '2024-01-15', NULL, NULL, '2028-01-15', 'INR', 'ACTIVE'),
    ('US912828ZT04', 'Simulated UST Benchmark', '4.25% Sim Treasury 2030 (Short Stub)', 'FIXED_RATE',
     100.000000, 0.04250000, 'SEMIANNUAL', '2024-05-01', '2024-08-15', NULL, '2030-08-15', 'USD', 'ACTIVE');

INSERT INTO bond_conventions (
    bond_id, day_count_convention, business_day_convention, yield_compounding, rounding_mode, price_scale, stub_type
)
SELECT id, 'THIRTY_360_US', 'MODIFIED_FOLLOWING', 'PERIODIC', 'HALF_EVEN', 6, 'NONE'
FROM bonds WHERE isin = 'IN0020250011';

INSERT INTO bond_conventions (
    bond_id, day_count_convention, business_day_convention, yield_compounding, rounding_mode, price_scale, stub_type
)
SELECT id, 'ACT_365F', 'FOLLOWING', 'PERIODIC', 'HALF_EVEN', 6, 'NONE'
FROM bonds WHERE isin = 'INE001A07019';

INSERT INTO bond_conventions (
    bond_id, day_count_convention, business_day_convention, yield_compounding, rounding_mode, price_scale, stub_type
)
SELECT id, 'ACT_ACT_ISDA', 'UNADJUSTED', 'PERIODIC', 'HALF_EVEN', 6, 'NONE'
FROM bonds WHERE isin = 'INE002B08025';

INSERT INTO bond_conventions (
    bond_id, day_count_convention, business_day_convention, yield_compounding, rounding_mode, price_scale, stub_type
)
SELECT id, 'ACT_ACT_ICMA', 'MODIFIED_FOLLOWING', 'PERIODIC', 'HALF_EVEN', 6, 'SHORT_FIRST'
FROM bonds WHERE isin = 'US912828ZT04';

INSERT INTO market_observations (
    instrument_code, quote_type, quote_value, currency, observed_at, source_name, is_simulated, notes
) VALUES
    ('IN0020250011', 'YIELD', 0.07050000, 'INR', CURRENT_TIMESTAMP(6), 'SIMULATED_SAMPLE', TRUE,
     'Simulated benchmark YTM quote for evaluation'),
    ('IN0020250011', 'CLEAN_PRICE', 1007.92000000, 'INR', CURRENT_TIMESTAMP(6), 'SIMULATED_SAMPLE', TRUE,
     'Simulated clean market price quote'),
    ('INE001A07019', 'YIELD', 0.08600000, 'INR', CURRENT_TIMESTAMP(6), 'SIMULATED_SAMPLE', TRUE,
     'Simulated corporate quarterly NCD YTM'),
    ('INE002B08025', 'YIELD', 0.07800000, 'INR', CURRENT_TIMESTAMP(6), 'SIMULATED_SAMPLE', TRUE,
     'Simulated zero-coupon YTM'),
    ('US912828ZT04', 'YIELD', 0.04350000, 'USD', DATE_SUB(CURRENT_TIMESTAMP(6), INTERVAL 240 MINUTE), 'SIMULATED_SAMPLE', TRUE,
     'Intentionally aged simulated quote to demonstrate stale-data detection');
