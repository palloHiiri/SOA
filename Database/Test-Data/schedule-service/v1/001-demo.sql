--liquibase formatted sql
--changeset railbooking-test-data:schedule-001
INSERT INTO stations(id,name,city) VALUES (1,'Ленинградский вокзал','Москва'),(2,'Московский вокзал','Санкт-Петербург');
INSERT INTO routes(id,name,origin_id,destination_id) VALUES (1,'Москва — Санкт-Петербург',1,2);
INSERT INTO trips(id,route_id,train_id,departure,arrival) VALUES (1001,1,1,(CURRENT_DATE + 1 + time '09:00') AT TIME ZONE 'Europe/Moscow',(CURRENT_DATE + 1 + time '13:00') AT TIME ZONE 'Europe/Moscow');
SELECT setval(pg_get_serial_sequence('stations','id'),10000,true);
SELECT setval(pg_get_serial_sequence('routes','id'),10000,true);
SELECT setval(pg_get_serial_sequence('trips','id'),10000,true);

--changeset railbooking-test-data:schedule-002-publish
UPDATE trips SET status='PUBLISHED' WHERE id=1001;
