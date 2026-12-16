--liquibase formatted sql

--changeset railbooking:orders-006-client-snapshot
ALTER TABLE orders ADD COLUMN client_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE orders ADD CONSTRAINT chk_orders_client_snapshot_object CHECK (jsonb_typeof(client_snapshot) = 'object');
