-- Flyway administra su historial con un usuario distinto del rol de la aplicación.
DO $$
BEGIN
    IF to_regrole('dlicias_app') IS NOT NULL THEN
        EXECUTE format('REVOKE ALL ON TABLE %I.flyway_schema_history FROM dlicias_app', current_schema());
    END IF;
END
$$;
