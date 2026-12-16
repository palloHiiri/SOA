--liquibase formatted sql

--changeset railbooking:booking-004-cancellation-permissions runOnChange:true
GRANT SELECT, INSERT, UPDATE, DELETE ON booking_order_cancellations TO "${runtime_db_user}";
