-- JapX Amazon RDS for PostgreSQL 16 Initial Administration & Least-Privilege Setup
--
-- EXECUTION INSTRUCTIONS (DO NOT RUN AGAINST UNAPPROVED / UNREVIEWED TARGETS):
--   1. Connect ONCE as the RDS master user (`japxadmin`, retrieved from RDS MasterUserSecret)
--      against database `japx` over verified TLS:
--
--      APP_DB_PASS="$(aws secretsmanager get-secret-value --region us-east-1 \
--        --secret-id japx/prod/db-app --query SecretString --output text | jq -r .password)"
--
--      psql "host=<rds-endpoint> port=5432 dbname=japx user=japxadmin sslmode=verify-full sslrootcert=/etc/ssl/certs/rds-global-bundle.pem" \
--        -v ON_ERROR_STOP=1 \
--        -v app_password="${APP_DB_PASS}" \
--        -f infra/sql/rds-bootstrap-least-privilege.sql
--
--   2. After this script completes, the Vibely Spring Boot application connects ONLY
--      as `japx_app` using Secrets Manager secret `japx/prod/db-app` and executes
--      Flyway migrations V1-V108 without ever holding RDS master (`rds_superuser`) access.

\echo '--- 1. Harden PUBLIC defaults on database japx and schema public ---'
REVOKE ALL ON DATABASE japx FROM PUBLIC;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;

\echo '--- 2. Install pg_trgm extension using authorized RDS admin account ---'
-- Required by Flyway V35__search_foundation.sql (GIN trigram indexes on users, videos, hashtags).
-- Because pg_trgm is pre-installed here by japxadmin, V35's `CREATE EXTENSION IF NOT EXISTS pg_trgm;`
-- executes cleanly as a no-op under the restricted `japx_app` role.
CREATE EXTENSION IF NOT EXISTS pg_trgm SCHEMA public;

\echo '--- 3. Create dedicated restricted JapX application role (no superuser / no role-admin) ---'
SELECT NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'japx_app') AS create_app_role \gset
\if :create_app_role
  CREATE ROLE japx_app
    LOGIN
    NOSUPERUSER
    NOCREATEDB
    NOCREATEROLE
    NOINHERIT
    NOREPLICATION
    NOBYPASSRLS
    PASSWORD :'app_password';
\else
  ALTER ROLE japx_app
    WITH LOGIN
    NOSUPERUSER
    NOCREATEDB
    NOCREATEROLE
    NOINHERIT
    NOREPLICATION
    NOBYPASSRLS
    PASSWORD :'app_password';
\endif

\echo '--- 4. Grant least-privilege database, schema, table, sequence, and function permissions ---'
GRANT CONNECT, TEMP ON DATABASE japx TO japx_app;
GRANT USAGE, CREATE ON SCHEMA public TO japx_app;

GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO japx_app;
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO japx_app;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO japx_app;

ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO japx_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO japx_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT EXECUTE ON FUNCTIONS TO japx_app;

\echo '--- Bootstrap complete. Verify role attributes below: ---'
SELECT rolname, rolsuper, rolinherit, rolcreaterole, rolcreatedb, rolbypassrls
FROM pg_roles
WHERE rolname IN ('japxadmin', 'japx_app');

-- OPTIONAL POST-MIGRATION STEADY-STATE HARDENING:
-- If you choose to execute Flyway migrations out-of-band using a dedicated CI migration role
-- (`japx_migrator`) and set `FLYWAY_ENABLED=false` on the ECS runtime service, run:
--   REVOKE CREATE ON SCHEMA public FROM japx_app;
-- That removes all DDL privileges (CREATE/DROP/ALTER) from runtime application connections
-- while preserving SELECT/INSERT/UPDATE/DELETE, sequence increments, and vibely_search_fold().
