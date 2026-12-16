--liquibase formatted sql
--changeset railbooking:004-inventory-write runOnChange:true
GRANT INSERT ON tickets TO "${runtime_db_user}";
