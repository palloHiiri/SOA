--liquibase formatted sql

--changeset railbooking:schedule-grant-runtime-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO "${runtime_db_user}";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO "${runtime_db_user}";
REVOKE ALL ON TABLE databasechangelog, databasechangeloglock FROM "${runtime_db_user}";
