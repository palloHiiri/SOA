--liquibase formatted sql
--changeset railbooking:002-trip-status
ALTER TABLE trips ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PUBLISHED'));
CREATE INDEX idx_trips_search ON trips(departure,route_id) WHERE status='PUBLISHED';
