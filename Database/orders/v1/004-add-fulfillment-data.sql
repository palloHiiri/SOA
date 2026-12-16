--liquibase formatted sql

--changeset railbooking:orders-004-fulfillment-data
ALTER TABLE orders ADD COLUMN fulfillment_data JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE orders ADD CONSTRAINT chk_orders_fulfillment_data_object CHECK (jsonb_typeof(fulfillment_data) = 'object');
