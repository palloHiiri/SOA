--liquibase formatted sql

--changeset railbooking:rating-001-create-currencies
CREATE TABLE currencies (
    currency_id SERIAL PRIMARY KEY,
    code VARCHAR(3) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    symbol VARCHAR(10) NOT NULL,
    minor_units SMALLINT NOT NULL DEFAULT 2,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_currencies_code CHECK (code ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_currencies_minor_units CHECK (minor_units BETWEEN 0 AND 4)
);

CREATE UNIQUE INDEX uq_currencies_default
    ON currencies (is_default)
    WHERE is_default = TRUE;

--changeset railbooking:rating-001a-json-pricing-validation splitStatements:false
CREATE FUNCTION is_nonnegative_numeric_json_object(pricing JSONB)
RETURNS BOOLEAN
LANGUAGE SQL
IMMUTABLE
AS $$
    SELECT CASE
        WHEN jsonb_typeof(pricing) = 'object' THEN NOT EXISTS (
            SELECT 1
            FROM jsonb_each(pricing) AS item
            WHERE jsonb_typeof(item.value) <> 'number'
               OR (item.value #>> '{}')::numeric < 0
        )
        ELSE FALSE
    END;
$$;

--changeset railbooking:rating-002-create-rate-plans
CREATE TABLE rate_plan (
    rtpl_id SERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    base_price NUMERIC(12, 2) NOT NULL,
    ticket_type_pricing JSONB NOT NULL DEFAULT '{}'::jsonb,
    benefit_type_pricing JSONB NOT NULL DEFAULT '{}'::jsonb,
    version_number INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_rate_plan_name CHECK (length(btrim(name)) > 0),
    CONSTRAINT ck_rate_plan_base_price CHECK (base_price >= 0),
    CONSTRAINT ck_rate_plan_version CHECK (version_number > 0),
    CONSTRAINT ck_rate_plan_ticket_pricing CHECK (is_nonnegative_numeric_json_object(ticket_type_pricing)),
    CONSTRAINT ck_rate_plan_benefit_pricing CHECK (is_nonnegative_numeric_json_object(benefit_type_pricing))
);

--changeset railbooking:rating-003-create-rate-plan-versions
CREATE TABLE rate_plan_versions (
    version_id SERIAL PRIMARY KEY,
    rtpl_id INTEGER NOT NULL REFERENCES rate_plan(rtpl_id) ON DELETE RESTRICT,
    version_number INTEGER NOT NULL,
    name VARCHAR(150) NOT NULL,
    base_price NUMERIC(12, 2) NOT NULL,
    ticket_type_pricing JSONB NOT NULL,
    benefit_type_pricing JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    changed_by VARCHAR(255) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rate_plan_versions_number UNIQUE (rtpl_id, version_number),
    CONSTRAINT ck_rate_plan_versions_price CHECK (base_price >= 0),
    CONSTRAINT ck_rate_plan_versions_ticket CHECK (is_nonnegative_numeric_json_object(ticket_type_pricing)),
    CONSTRAINT ck_rate_plan_versions_benefit CHECK (is_nonnegative_numeric_json_object(benefit_type_pricing))
);

--changeset railbooking:rating-004-create-carriage-rate-plan
CREATE TABLE carriage_rate_plan (
    carriage_id BIGINT PRIMARY KEY,
    rtpl_id INTEGER NOT NULL REFERENCES rate_plan(rtpl_id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_carriage_rate_plan_carriage_id CHECK (carriage_id > 0)
);

CREATE INDEX ix_carriage_rate_plan_rtpl_id ON carriage_rate_plan(rtpl_id);

--changeset railbooking:rating-005-set-updated-at-function splitStatements:false
CREATE FUNCTION set_updated_at() RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

--changeset railbooking:rating-006-trigger-rate-plan
CREATE TRIGGER trg_rate_plan_updated_at
    BEFORE UPDATE ON rate_plan
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

--changeset railbooking:rating-007-trigger-carriage-rate-plan
CREATE TRIGGER trg_carriage_rate_plan_updated_at
    BEFORE UPDATE ON carriage_rate_plan
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
