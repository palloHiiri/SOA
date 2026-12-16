--liquibase formatted sql

--changeset railbooking:orders-008-notification-email
ALTER TABLE orders ADD COLUMN notification_email VARCHAR(254);
UPDATE orders SET notification_email = COALESCE(client_snapshot->>'email', 'unknown@invalid.local') WHERE notification_email IS NULL;
ALTER TABLE orders ALTER COLUMN notification_email SET NOT NULL;
ALTER TABLE orders ADD CONSTRAINT chk_orders_notification_email CHECK (
    notification_email ~ '^[^[:space:]@]+@[^[:space:]@]+\.[^[:space:]@]+$'
);
