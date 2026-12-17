#!/bin/bash
# Runs ONCE, the first time the PostgreSQL container initialises an empty data directory
# (files in /docker-entrypoint-initdb.d are executed by the official image).
#
# It creates a DEDICATED application role and the databases it owns, so the application never connects as the
# PostgreSQL superuser. All values come from environment variables (see .env.example); nothing is hardcoded.
set -euo pipefail

: "${APP_DB_USER:?APP_DB_USER is required}"
: "${APP_DB_PASSWORD:?APP_DB_PASSWORD is required}"
: "${APP_DB_NAME:?APP_DB_NAME is required}"
: "${APP_TEST_DB_NAME:?APP_TEST_DB_NAME is required}"

# psql variables (:"name" = quoted identifier, :'name' = quoted literal) avoid any SQL injection via env values.
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
     -v app_user="$APP_DB_USER" -v app_password="$APP_DB_PASSWORD" \
     -v app_db="$APP_DB_NAME" -v test_db="$APP_TEST_DB_NAME" <<-'EOSQL'
    CREATE ROLE :"app_user" LOGIN PASSWORD :'app_password'
        NOSUPERUSER NOCREATEDB NOCREATEROLE;

    -- The application owns its databases (needed so Flyway can create tables) but nothing else.
    CREATE DATABASE :"app_db"  OWNER :"app_user";
    CREATE DATABASE :"test_db" OWNER :"app_user";

    REVOKE ALL ON DATABASE :"app_db"  FROM PUBLIC;
    REVOKE ALL ON DATABASE :"test_db" FROM PUBLIC;
EOSQL

echo "Created application role '${APP_DB_USER}' and databases '${APP_DB_NAME}', '${APP_TEST_DB_NAME}'."
