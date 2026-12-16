--liquibase formatted sql

--changeset railbooking:orders-007-cart-item-position
ALTER TABLE order_cart_items ADD COLUMN cart_item_position INTEGER;
UPDATE order_cart_items SET cart_item_position = position_value FROM (
    SELECT order_cart_item_id, (row_number() OVER (PARTITION BY order_id ORDER BY order_cart_item_id) - 1)::INTEGER AS position_value
    FROM order_cart_items
) positions WHERE positions.order_cart_item_id = order_cart_items.order_cart_item_id;
ALTER TABLE order_cart_items ALTER COLUMN cart_item_position SET NOT NULL;
ALTER TABLE order_cart_items ADD CONSTRAINT uq_order_cart_item_position UNIQUE (order_id, cart_item_position);
