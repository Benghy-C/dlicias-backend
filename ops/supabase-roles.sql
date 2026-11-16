-- Ejecutar una vez como administrador de PostgreSQL en un proyecto nuevo.
-- Establecer las contraseñas por separado y conservarlas fuera del repositorio.
CREATE ROLE dlicias_migrator LOGIN;
CREATE ROLE dlicias_app LOGIN;
GRANT dlicias_migrator TO CURRENT_USER;
CREATE SCHEMA dlicias AUTHORIZATION dlicias_migrator;
REVOKE ALL ON SCHEMA dlicias FROM PUBLIC;
GRANT CONNECT ON DATABASE postgres TO dlicias_migrator, dlicias_app;
GRANT USAGE ON SCHEMA dlicias TO dlicias_app;
ALTER DEFAULT PRIVILEGES FOR ROLE dlicias_migrator IN SCHEMA dlicias
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO dlicias_app;
ALTER DEFAULT PRIVILEGES FOR ROLE dlicias_migrator IN SCHEMA dlicias
    GRANT USAGE, SELECT ON SEQUENCES TO dlicias_app;
