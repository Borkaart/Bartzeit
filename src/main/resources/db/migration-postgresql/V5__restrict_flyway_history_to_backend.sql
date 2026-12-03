-- Flyway's own history table lives in the public schema, so Supabase exposes it through the
-- Data API like any other table. Close it to the API roles: Flyway connects as the table
-- owner, which keeps full access and bypasses RLS, so no policy is needed.
REVOKE ALL PRIVILEGES ON TABLE flyway_schema_history FROM PUBLIC, anon, authenticated;

ALTER TABLE flyway_schema_history ENABLE ROW LEVEL SECURITY;
