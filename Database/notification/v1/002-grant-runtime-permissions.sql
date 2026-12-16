--liquibase formatted sql

--changeset railbooking:notification-002-runtime-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT ON message_processing_states TO "${runtime_db_user}";
GRANT SELECT, INSERT, UPDATE, DELETE ON
    notification_deliveries,
    inbox_messages,
    outbox_messages
TO "${runtime_db_user}";
ALTER DEFAULT PRIVILEGES FOR ROLE "${migrator_db_user}" IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO "${runtime_db_user}";
