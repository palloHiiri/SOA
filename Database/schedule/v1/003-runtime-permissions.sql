--liquibase formatted sql
--changeset railbooking:schedule-runtime-metadata-permissions runOnChange:true
REVOKE ALL ON TABLE databasechangelog, databasechangeloglock FROM "${runtime_db_user}";
