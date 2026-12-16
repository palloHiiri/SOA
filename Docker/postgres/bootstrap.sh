#!/bin/sh
set -eu

export PGPASSWORD="$POSTGRES_PASSWORD"

attempt=1
until psql --host=postgres --username="$POSTGRES_USER" --dbname=postgres --no-password -c 'SELECT 1' >/dev/null 2>&1; do
  if [ "$attempt" -ge 30 ]; then
    echo "PostgreSQL did not become available after 60 seconds" >&2
    exit 1
  fi
  echo "Waiting for PostgreSQL (attempt $attempt/30)..."
  attempt=$((attempt + 1))
  sleep 2
done

psql \
  --host=postgres \
  --username="$POSTGRES_USER" \
  --dbname=postgres \
  --set=clients_db_user="$CLIENTS_DB_USER" \
  --set=clients_db_password="$CLIENTS_DB_PASSWORD" \
  --set=clients_migrator_user="$CLIENTS_DB_MIGRATOR_USER" \
  --set=clients_migrator_password="$CLIENTS_DB_MIGRATOR_PASSWORD" \
  --set=fleet_db_user="$FLEET_DB_USER" \
  --set=fleet_db_password="$FLEET_DB_PASSWORD" \
  --set=fleet_migrator_user="$FLEET_DB_MIGRATOR_USER" \
  --set=fleet_migrator_password="$FLEET_DB_MIGRATOR_PASSWORD" \
  --set=schedule_db_user="$SCHEDULE_DB_USER" \
  --set=schedule_db_password="$SCHEDULE_DB_PASSWORD" \
  --set=schedule_migrator_user="$SCHEDULE_DB_MIGRATOR_USER" \
  --set=schedule_migrator_password="$SCHEDULE_DB_MIGRATOR_PASSWORD" \
  --set=tickets_db_user="$TICKETS_DB_USER" \
  --set=tickets_db_password="$TICKETS_DB_PASSWORD" \
  --set=tickets_migrator_user="$TICKETS_DB_MIGRATOR_USER" \
  --set=tickets_migrator_password="$TICKETS_DB_MIGRATOR_PASSWORD" \
  --set=rating_db_user="$RATING_DB_USER" \
  --set=rating_db_password="$RATING_DB_PASSWORD" \
  --set=rating_migrator_user="$RATING_DB_MIGRATOR_USER" \
  --set=rating_migrator_password="$RATING_DB_MIGRATOR_PASSWORD" \
  --set=booking_db_user="$BOOKING_DB_USER" \
  --set=booking_db_password="$BOOKING_DB_PASSWORD" \
  --set=booking_migrator_user="$BOOKING_DB_MIGRATOR_USER" \
  --set=booking_migrator_password="$BOOKING_DB_MIGRATOR_PASSWORD" \
  --set=orders_db_user="$ORDERS_DB_USER" \
  --set=orders_db_password="$ORDERS_DB_PASSWORD" \
  --set=orders_migrator_user="$ORDERS_DB_MIGRATOR_USER" \
  --set=orders_migrator_password="$ORDERS_DB_MIGRATOR_PASSWORD" \
  --set=payments_db_user="$PAYMENTS_DB_USER" \
  --set=payments_db_password="$PAYMENTS_DB_PASSWORD" \
  --set=payments_migrator_user="$PAYMENTS_DB_MIGRATOR_USER" \
  --set=payments_migrator_password="$PAYMENTS_DB_MIGRATOR_PASSWORD" \
  --set=templator_db_user="$TEMPLATOR_DB_USER" \
  --set=templator_db_password="$TEMPLATOR_DB_PASSWORD" \
  --set=templator_migrator_user="$TEMPLATOR_DB_MIGRATOR_USER" \
  --set=templator_migrator_password="$TEMPLATOR_DB_MIGRATOR_PASSWORD" \
  --set=notification_db_user="$NOTIFICATION_DB_USER" \
  --set=notification_db_password="$NOTIFICATION_DB_PASSWORD" \
  --set=notification_migrator_user="$NOTIFICATION_DB_MIGRATOR_USER" \
  --set=notification_migrator_password="$NOTIFICATION_DB_MIGRATOR_PASSWORD" \
  --set=conductor_db_user="$CONDUCTOR_DB_USER" \
  --set=conductor_db_password="$CONDUCTOR_DB_PASSWORD" \
  --set=keycloak_db="$KEYCLOAK_DB" \
  --set=keycloak_db_user="$KEYCLOAK_DB_USER" \
  --set=keycloak_db_password="$KEYCLOAK_DB_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'clients_db_user', :'clients_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'clients_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'clients_db_user', :'clients_db_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'clients_migrator_user', :'clients_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'clients_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'clients_migrator_user', :'clients_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'tickets_db_user', :'tickets_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'tickets_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'tickets_db_user', :'tickets_db_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'tickets_migrator_user', :'tickets_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'tickets_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'tickets_migrator_user', :'tickets_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'rating_db_user', :'rating_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'rating_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'rating_db_user', :'rating_db_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'rating_migrator_user', :'rating_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'rating_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'rating_migrator_user', :'rating_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'booking_db_user', :'booking_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'booking_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'booking_db_user', :'booking_db_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'booking_migrator_user', :'booking_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'booking_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'booking_migrator_user', :'booking_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'orders_db_user', :'orders_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'orders_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'orders_db_user', :'orders_db_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'orders_migrator_user', :'orders_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'orders_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'orders_migrator_user', :'orders_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'payments_db_user', :'payments_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'payments_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'payments_db_user', :'payments_db_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'payments_migrator_user', :'payments_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'payments_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'payments_migrator_user', :'payments_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'templator_db_user', :'templator_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'templator_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'templator_db_user', :'templator_db_password')
\gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'templator_migrator_user', :'templator_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'templator_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'templator_migrator_user', :'templator_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'notification_db_user', :'notification_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'notification_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'notification_db_user', :'notification_db_password')
\gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'notification_migrator_user', :'notification_migrator_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'notification_migrator_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'notification_migrator_user', :'notification_migrator_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'conductor_db_user', :'conductor_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'conductor_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'conductor_db_user', :'conductor_db_password')
\gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'keycloak_db_user', :'keycloak_db_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'keycloak_db_user')
\gexec
SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'keycloak_db_user', :'keycloak_db_password')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'clientsdb', :'clients_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'clientsdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'clientsdb', :'clients_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'ticketsdb', :'tickets_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'ticketsdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'ticketsdb', :'tickets_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'ratingdb', :'rating_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'ratingdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'ratingdb', :'rating_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'bookingdb', :'booking_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'bookingdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'bookingdb', :'booking_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'ordersdb', :'orders_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'ordersdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'ordersdb', :'orders_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'paymentsdb', :'payments_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'paymentsdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'paymentsdb', :'payments_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'templatorsdb', :'templator_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'templatorsdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'templatorsdb', :'templator_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'notificationdb', :'notification_migrator_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'notificationdb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'notificationdb', :'notification_migrator_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', 'conductordb', :'conductor_db_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'conductordb')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', 'conductordb', :'conductor_db_user')
\gexec

SELECT format('CREATE DATABASE %I OWNER %I', :'keycloak_db', :'keycloak_db_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = :'keycloak_db')
\gexec
SELECT format('ALTER DATABASE %I OWNER TO %I', :'keycloak_db', :'keycloak_db_user')
\gexec
GRANT CONNECT ON DATABASE clientsdb TO :"clients_db_user";
GRANT CONNECT ON DATABASE ticketsdb TO :"tickets_db_user";
GRANT CONNECT ON DATABASE ratingdb TO :"rating_db_user";
GRANT CONNECT ON DATABASE bookingdb TO :"booking_db_user";
GRANT CONNECT ON DATABASE ordersdb TO :"orders_db_user";
GRANT CONNECT ON DATABASE paymentsdb TO :"payments_db_user";
GRANT CONNECT ON DATABASE templatorsdb TO :"templator_db_user";
GRANT CONNECT ON DATABASE notificationdb TO :"notification_db_user";
GRANT CONNECT ON DATABASE conductordb TO :"conductor_db_user";
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'fleet_db_user', :'fleet_db_password') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname=:'fleet_db_user')
\gexec
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', :'fleet_db_user', :'fleet_db_password')
\gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'fleet_migrator_user', :'fleet_migrator_password') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname=:'fleet_migrator_user')
\gexec
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', :'fleet_migrator_user', :'fleet_migrator_password')
\gexec
SELECT format('CREATE DATABASE %I OWNER %I', 'fleetdb', :'fleet_migrator_user') WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname='fleetdb')
\gexec
GRANT CONNECT ON DATABASE fleetdb TO :"fleet_db_user";

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'schedule_db_user', :'schedule_db_password') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname=:'schedule_db_user')
\gexec
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', :'schedule_db_user', :'schedule_db_password')
\gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'schedule_migrator_user', :'schedule_migrator_password') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname=:'schedule_migrator_user')
\gexec
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', :'schedule_migrator_user', :'schedule_migrator_password')
\gexec
SELECT format('CREATE DATABASE %I OWNER %I', 'scheduledb', :'schedule_migrator_user') WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname='scheduledb')
\gexec
GRANT CONNECT ON DATABASE scheduledb TO :"schedule_db_user";

SQL
