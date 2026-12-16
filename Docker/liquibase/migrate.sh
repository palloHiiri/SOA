#!/bin/sh
set -eu

MAX_ATTEMPTS="${MAX_ATTEMPTS:-10}"
RETRY_DELAY_SECONDS="${RETRY_DELAY_SECONDS:-3}"
CONNECT_TIMEOUT_SECONDS="${CONNECT_TIMEOUT_SECONDS:-3}"

run_backend() {
  backend="$1"
  database="$2"
  changelog="$3"
  migrator_username="$4"
  migrator_password="$5"
  runtime_username="$6"
  runtime_identifier=$(printf '%s' "$runtime_username" | sed 's/"/""/g')
  migrator_identifier=$(printf '%s' "$migrator_username" | sed 's/"/""/g')
  attempt=1

  echo "==> Migrating ${backend} -> ${database}"

  while [ "$attempt" -le "$MAX_ATTEMPTS" ]; do
    if liquibase \
      --search-path=/liquibase/changelog \
      update \
      --url="jdbc:postgresql://postgres:5432/${database}?sslmode=disable&connectTimeout=${CONNECT_TIMEOUT_SECONDS}" \
      --username="$migrator_username" \
      --password="$migrator_password" \
      --changelog-file="${changelog}" \
      "-Druntime_db_user=${runtime_identifier}" \
      "-Dmigrator_db_user=${migrator_identifier}"
    then
      echo "<== Migration ${backend} completed"
      return 0
    fi

    if [ "$attempt" -ge "$MAX_ATTEMPTS" ]; then
      break
    fi

    echo "Migration ${backend} attempt ${attempt}/${MAX_ATTEMPTS} failed; retrying in ${RETRY_DELAY_SECONDS}s..." >&2
    sleep "$RETRY_DELAY_SECONDS"
    attempt=$((attempt + 1))
  done

  echo "Migration ${backend} failed after ${MAX_ATTEMPTS} attempts" >&2
  return 1
}

run_backend "client" "clientsdb" "client/changelog.yaml" "$CLIENTS_DB_MIGRATOR_USER" "$CLIENTS_DB_MIGRATOR_PASSWORD" "$CLIENTS_DB_USER"
run_backend "tickets" "ticketsdb" "tickets/changelog.yaml" "$TICKETS_DB_MIGRATOR_USER" "$TICKETS_DB_MIGRATOR_PASSWORD" "$TICKETS_DB_USER"
run_backend "rating" "ratingdb" "rating/changelog.yaml" "$RATING_DB_MIGRATOR_USER" "$RATING_DB_MIGRATOR_PASSWORD" "$RATING_DB_USER"
run_backend "booking" "bookingdb" "booking/changelog.yaml" "$BOOKING_DB_MIGRATOR_USER" "$BOOKING_DB_MIGRATOR_PASSWORD" "$BOOKING_DB_USER"
run_backend "orders" "ordersdb" "orders/changelog.yaml" "$ORDERS_DB_MIGRATOR_USER" "$ORDERS_DB_MIGRATOR_PASSWORD" "$ORDERS_DB_USER"
run_backend "payments" "paymentsdb" "payments/changelog.yaml" "$PAYMENTS_DB_MIGRATOR_USER" "$PAYMENTS_DB_MIGRATOR_PASSWORD" "$PAYMENTS_DB_USER"
run_backend "templator" "templatorsdb" "templator/changelog.yaml" "$TEMPLATOR_DB_MIGRATOR_USER" "$TEMPLATOR_DB_MIGRATOR_PASSWORD" "$TEMPLATOR_DB_USER"
run_backend "notification" "notificationdb" "notification/changelog.yaml" "$NOTIFICATION_DB_MIGRATOR_USER" "$NOTIFICATION_DB_MIGRATOR_PASSWORD" "$NOTIFICATION_DB_USER"
run_backend "fleet" "fleetdb" "fleet/changelog.yaml" "$FLEET_DB_MIGRATOR_USER" "$FLEET_DB_MIGRATOR_PASSWORD" "$FLEET_DB_USER"
run_backend "schedule" "scheduledb" "schedule/changelog.yaml" "$SCHEDULE_DB_MIGRATOR_USER" "$SCHEDULE_DB_MIGRATOR_PASSWORD" "$SCHEDULE_DB_USER"

run_backend "client test data" "clientsdb" "Test-Data/client-service/changelog.yaml" "$CLIENTS_DB_MIGRATOR_USER" "$CLIENTS_DB_MIGRATOR_PASSWORD" "$CLIENTS_DB_USER"
run_backend "ticket test data" "ticketsdb" "Test-Data/tickets-service/changelog.yaml" "$TICKETS_DB_MIGRATOR_USER" "$TICKETS_DB_MIGRATOR_PASSWORD" "$TICKETS_DB_USER"
run_backend "rating test data" "ratingdb" "Test-Data/rating-service/changelog.yaml" "$RATING_DB_MIGRATOR_USER" "$RATING_DB_MIGRATOR_PASSWORD" "$RATING_DB_USER"
run_backend "fleet test data" "fleetdb" "Test-Data/fleet-service/changelog.yaml" "$FLEET_DB_MIGRATOR_USER" "$FLEET_DB_MIGRATOR_PASSWORD" "$FLEET_DB_USER"
run_backend "schedule test data" "scheduledb" "Test-Data/schedule-service/changelog.yaml" "$SCHEDULE_DB_MIGRATOR_USER" "$SCHEDULE_DB_MIGRATOR_PASSWORD" "$SCHEDULE_DB_USER"
