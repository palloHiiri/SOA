--liquibase formatted sql

--changeset railbooking:orders-002-runtime-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT ON message_processing_states TO "${runtime_db_user}";
GRANT SELECT, INSERT, UPDATE, DELETE ON
    orders,
    order_passenger_snapshots,
    order_items,
    order_item_snapshots,
    order_cart_items,
    inbox_messages,
    outbox_messages
TO "${runtime_db_user}";
ALTER DEFAULT PRIVILEGES FOR ROLE "${migrator_db_user}" IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO "${runtime_db_user}";
