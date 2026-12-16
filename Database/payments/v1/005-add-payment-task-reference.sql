--liquibase formatted sql

--changeset railbooking:payments-005-payment-task-reference
ALTER TABLE payment_sessions ADD COLUMN payment_task_ref_name VARCHAR(100);
