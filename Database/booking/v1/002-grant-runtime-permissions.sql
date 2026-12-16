--liquibase formatted sql

--changeset railbooking:booking-002-runtime-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT ON booking_states, change_reasons, message_processing_states TO "${runtime_db_user}";
GRANT SELECT, INSERT, UPDATE, DELETE ON bookings, booking_histories, inbox_messages, outbox_messages TO "${runtime_db_user}";
