--liquibase formatted sql

--changeset railbooking:rating-006-grant-runtime-permissions runOnChange:true
GRANT USAGE ON SCHEMA public TO "${runtime_db_user}";
GRANT SELECT ON TABLE currencies TO "${runtime_db_user}";
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE rate_plan, carriage_rate_plan TO "${runtime_db_user}";
GRANT SELECT, INSERT ON TABLE rate_plan_versions TO "${runtime_db_user}";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO "${runtime_db_user}";
