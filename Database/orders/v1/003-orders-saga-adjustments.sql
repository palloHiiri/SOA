--liquibase formatted sql

--changeset railbooking:orders-003-saga-adjustments
ALTER TABLE orders ADD COLUMN client_subject VARCHAR(255);
UPDATE orders SET client_subject = '' WHERE client_subject IS NULL;
ALTER TABLE orders ALTER COLUMN client_subject SET NOT NULL;

ALTER TABLE orders ADD COLUMN request_hash VARCHAR(64);
UPDATE orders SET request_hash = repeat('0', 64) WHERE request_hash IS NULL;
ALTER TABLE orders ALTER COLUMN request_hash SET NOT NULL;

ALTER TABLE order_cart_items ADD COLUMN order_cart_item_id UUID;
UPDATE order_cart_items SET order_cart_item_id = gen_random_uuid() WHERE order_cart_item_id IS NULL;
ALTER TABLE order_cart_items ALTER COLUMN order_cart_item_id SET NOT NULL;
ALTER TABLE order_cart_items DROP CONSTRAINT order_cart_items_pkey;
ALTER TABLE order_cart_items ADD CONSTRAINT pk_order_cart_items PRIMARY KEY (order_cart_item_id);
ALTER TABLE order_cart_items ADD CONSTRAINT uq_order_cart_item UNIQUE (order_id, cart_item_id);
