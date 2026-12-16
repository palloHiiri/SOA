--liquibase formatted sql

--changeset railbooking:009-grant-cart-operations-permissions runOnChange:true
GRANT SELECT, INSERT, UPDATE, DELETE ON cart_operations TO "${runtime_db_user}";
