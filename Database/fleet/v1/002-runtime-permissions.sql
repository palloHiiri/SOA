--liquibase formatted sql
--changeset railbooking:fleet-runtime-metadata-permissions runOnChange:true
REVOKE ALL ON TABLE databasechangelog, databasechangeloglock FROM "${runtime_db_user}";
