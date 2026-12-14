#!/bin/sh
(
set -eu

migrator_password=$(cat /run/secrets/db_migrator)
runtime_password=$(cat /run/secrets/db_runtime)
: "${migrator_password:?Archivo de contraseña del migrador vacío}"
: "${runtime_password:?Archivo de contraseña de runtime vacío}"
export migrator_password runtime_password

psql --no-psqlrc --set=ON_ERROR_STOP=1 --single-transaction --file=- \
  --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
\getenv migrator_password migrator_password
\getenv runtime_password runtime_password

CREATE ROLE navispace_owner NOLOGIN;
CREATE ROLE navispace_migrator LOGIN NOINHERIT PASSWORD :'migrator_password';
CREATE ROLE navispace_runtime LOGIN NOINHERIT PASSWORD :'runtime_password';
GRANT navispace_owner TO navispace_migrator WITH INHERIT FALSE;

REVOKE CONNECT, TEMPORARY ON DATABASE navispace FROM PUBLIC;
GRANT CONNECT ON DATABASE navispace TO navispace_migrator, navispace_runtime;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA navispace AUTHORIZATION navispace_owner;
GRANT USAGE ON SCHEMA navispace TO navispace_runtime;
CREATE EXTENSION IF NOT EXISTS postgis WITH SCHEMA public;
SQL
)
