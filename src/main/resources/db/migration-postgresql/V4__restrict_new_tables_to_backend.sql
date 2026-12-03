-- Same access model as V2, applied to the tables created in V3.
REVOKE ALL PRIVILEGES ON TABLE
    customer_accounts,
    schedule_blocks
FROM PUBLIC, anon, authenticated;

GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    customer_accounts,
    schedule_blocks
TO CURRENT_USER;

ALTER TABLE customer_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE schedule_blocks ENABLE ROW LEVEL SECURITY;

CREATE POLICY bartzeit_backend_access ON customer_accounts
    TO CURRENT_USER
    USING (true)
    WITH CHECK (true);

CREATE POLICY bartzeit_backend_access ON schedule_blocks
    TO CURRENT_USER
    USING (true)
    WITH CHECK (true);
