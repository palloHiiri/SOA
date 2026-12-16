--liquibase formatted sql

--changeset railbooking:007-grant-runtime-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE clients, passengers, passenger_document, client_cart TO "${runtime_db_user}";
GRANT SELECT ON TABLE document_types, benefit_types TO "${runtime_db_user}";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO "${runtime_db_user}";
