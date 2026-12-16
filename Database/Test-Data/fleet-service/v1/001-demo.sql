--liquibase formatted sql
--changeset railbooking-test-data:fleet-001
INSERT INTO depots(id,name,city) VALUES (1,'Московское депо','Москва');
INSERT INTO trains(id,number,depot_id) VALUES (1,'Сапсан 756А',1);
INSERT INTO carriages(id,train_id,number,seat_count,ticket_type_id) VALUES (25,1,1,3,1),(26,1,2,1,1);
SELECT setval(pg_get_serial_sequence('depots','id'),10000,true);
SELECT setval(pg_get_serial_sequence('trains','id'),10000,true);
SELECT setval(pg_get_serial_sequence('carriages','id'),10000,true);
