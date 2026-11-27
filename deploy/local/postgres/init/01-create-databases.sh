#!/bin/sh
# Creates one database + owner role per service (database-per-service, see docs/adr/0002).
# Runs only on first start of an empty volume. Add new services here as they are built.
set -eu

for svc in keycloak platform identity audit config organization core_hr time payroll workflow notification document; do
  echo "Creating database and role: ${svc}"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<-SQL
    CREATE ROLE ${svc} LOGIN PASSWORD '${HRMS_DB_PASSWORD}';
    CREATE DATABASE ${svc} OWNER ${svc};
    REVOKE ALL ON DATABASE ${svc} FROM PUBLIC;
SQL
done
