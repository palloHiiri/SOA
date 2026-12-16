--liquibase formatted sql

--changeset railbooking:005-create-benefit-types
CREATE TABLE benefit_types (
    id SERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
ALTER TABLE passengers
    ADD CONSTRAINT fk_passengers_benefit_type
    FOREIGN KEY (benefit_id) REFERENCES benefit_types(id) ON DELETE RESTRICT;
CREATE INDEX idx_passengers_benefit_id ON passengers(benefit_id);
INSERT INTO benefit_types (code, name, description) VALUES
    ('STUDENT', 'Студенческая льгота', 'Справочный тип льготы; применимость проверяется бизнес-правилами'),
    ('CHILD', 'Детская льгота', 'Справочный тип льготы; применимость проверяется бизнес-правилами'),
    ('DISABILITY', 'Льгота по инвалидности', 'Справочный тип льготы; применимость проверяется бизнес-правилами');
