--liquibase formatted sql

--changeset railbooking-test-data:rating-001
INSERT INTO currencies (currency_id, code, name, symbol, minor_units, is_default)
VALUES
    (1, 'EUR', 'Евро', '€', 2, TRUE),
    (2, 'USD', 'Доллар США', '$', 2, FALSE)
ON CONFLICT (currency_id) DO NOTHING;

SELECT setval(pg_get_serial_sequence('currencies', 'currency_id'),
    GREATEST((SELECT COALESCE(MAX(currency_id), 1) FROM currencies), 1), TRUE);

INSERT INTO rate_plan (rtpl_id, name, base_price, ticket_type_pricing, benefit_type_pricing, version_number)
VALUES
    (1, 'Стандартный тариф', 1000.00,
     '{"ECONOMY": 1.0, "BUSINESS": 1.6}'::jsonb,
     '{"STUDENT": 0.5, "CHILD": 0.1, "DISABILITY": 0}'::jsonb, 1),
    (2, 'Тариф вагона повышенной комфортности', 1500.00,
     '{"ECONOMY": 1.0, "BUSINESS": 1.8}'::jsonb,
     '{"STUDENT": 0.7, "CHILD": 0.2, "DISABILITY": 0}'::jsonb, 1)
ON CONFLICT (rtpl_id) DO NOTHING;

SELECT setval(pg_get_serial_sequence('rate_plan', 'rtpl_id'),
    GREATEST((SELECT COALESCE(MAX(rtpl_id), 1) FROM rate_plan), 1), TRUE);

INSERT INTO carriage_rate_plan (carriage_id, rtpl_id)
VALUES (25, 1), (26, 2)
ON CONFLICT (carriage_id) DO NOTHING;
