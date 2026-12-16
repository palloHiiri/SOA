--liquibase formatted sql

--changeset railbooking:booking-003-regrant-runtime-read-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT ON ALL TABLES IN SCHEMA public TO "${runtime_db_user}";
ALTER DEFAULT PRIVILEGES FOR ROLE "${migrator_db_user}" IN SCHEMA public
    GRANT SELECT ON TABLES TO "${runtime_db_user}";
