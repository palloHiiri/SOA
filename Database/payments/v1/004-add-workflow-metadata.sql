--liquibase formatted sql

--changeset railbooking:payments-004-workflow-metadata
ALTER TABLE payment_sessions ADD COLUMN workflow_id VARCHAR(100);
ALTER TABLE payment_sessions ADD COLUMN task_ref_name VARCHAR(100);
