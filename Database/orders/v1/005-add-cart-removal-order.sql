--liquibase formatted sql

--changeset railbooking:orders-005-cart-removal-order
ALTER TABLE order_cart_items ADD COLUMN removed_position INTEGER;
ALTER TABLE order_cart_items ADD CONSTRAINT chk_order_cart_removed_position CHECK (
    (removed_by_checkout = FALSE AND removed_position IS NULL)
    OR (removed_by_checkout = TRUE AND removed_position IS NOT NULL AND removed_position >= 0)
);
