--liquibase formatted sql

--changeset railbooking:003-grant-runtime-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT ON TABLE tickets, ticket_types TO "${runtime_db_user}";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO "${runtime_db_user}";
