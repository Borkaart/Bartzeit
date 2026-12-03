-- Flyway's own history table lives in the public schema, so Supabase exposes it through the
-- Data API like any other table. Close it to the API roles.
--
-- This is an afterMigrate callback, not a versioned migration: during migrate Flyway keeps the
-- history table open on its own connection, so ALTER TABLE on it from a migration waits for a
-- lock that is never released (statement timeout). After migrate that lock is gone.
-- It runs on every startup, so each step only acts when needed and takes no lock otherwise.
-- Flyway connects as the table owner, which keeps full access and bypasses RLS.
DO $$
DECLARE
    api_role text;
BEGIN
    IF to_regclass('public.flyway_schema_history') IS NULL THEN
        RETURN;
    END IF;

    FOREACH api_role IN ARRAY ARRAY['anon', 'authenticated'] LOOP
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = api_role)
           AND has_table_privilege(api_role, 'public.flyway_schema_history',
                                   'SELECT, INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER') THEN
            -- A grant to PUBLIC also reaches the API roles, so revoke both.
            EXECUTE format('REVOKE ALL PRIVILEGES ON TABLE public.flyway_schema_history FROM PUBLIC, %I', api_role);
        END IF;
    END LOOP;

    IF NOT (SELECT relrowsecurity FROM pg_class WHERE oid = 'public.flyway_schema_history'::regclass) THEN
        ALTER TABLE public.flyway_schema_history ENABLE ROW LEVEL SECURITY;
    END IF;
END
$$;
