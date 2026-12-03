-- V3: customer self-service accounts, barber login linking, schedule blocks,
-- tenant business settings and appointment price/source snapshot.
-- Written in portable SQL so it runs on PostgreSQL and on the H2 test database.

-- Tenant business settings -------------------------------------------------
ALTER TABLE tenants ADD COLUMN description VARCHAR(500);
ALTER TABLE tenants ADD COLUMN opening_time TIME NOT NULL DEFAULT '09:00:00';
ALTER TABLE tenants ADD COLUMN closing_time TIME NOT NULL DEFAULT '20:00:00';
ALTER TABLE tenants ADD COLUMN slot_interval_minutes INTEGER NOT NULL DEFAULT 30;
ALTER TABLE tenants ADD COLUMN public_listing BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE tenants ADD CONSTRAINT tenants_business_hours_check CHECK (closing_time > opening_time);
ALTER TABLE tenants ADD CONSTRAINT tenants_slot_interval_check CHECK (slot_interval_minutes BETWEEN 5 AND 120);

-- Users: add the BARBER role. The original column-level CHECK has a
-- database-generated name, so the column is rebuilt to replace it portably.
DROP INDEX idx_users_tenant_role;
ALTER TABLE users ADD COLUMN account_role VARCHAR(24);
UPDATE users SET account_role = role;
ALTER TABLE users DROP COLUMN role;
ALTER TABLE users RENAME COLUMN account_role TO role;
ALTER TABLE users ALTER COLUMN role SET NOT NULL;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('OWNER', 'STAFF', 'BARBER'));
CREATE INDEX idx_users_tenant_role ON users (tenant_id, role);

-- Users: optional link from a login account to a barber profile in the same tenant.
ALTER TABLE users ADD COLUMN barber_id UUID;
ALTER TABLE users ADD CONSTRAINT fk_users_barber FOREIGN KEY (barber_id, tenant_id) REFERENCES barbers (id, tenant_id);
CREATE UNIQUE INDEX ux_users_barber ON users (barber_id);

-- Customer self-service accounts (marketplace level, not tenant scoped) ----
CREATE TABLE customer_accounts (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(254) NOT NULL UNIQUE,
    phone VARCHAR(40),
    password_hash VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- A tenant customer record may belong to one customer account; one record per account per tenant.
ALTER TABLE customers ADD COLUMN account_id UUID;
ALTER TABLE customers ADD CONSTRAINT fk_customers_account FOREIGN KEY (account_id) REFERENCES customer_accounts (id);
CREATE UNIQUE INDEX ux_customers_tenant_account ON customers (tenant_id, account_id);
CREATE INDEX idx_customers_account ON customers (account_id);

-- Appointments: price snapshot and booking source ---------------------------
ALTER TABLE appointments ADD COLUMN price NUMERIC(10, 2);
UPDATE appointments SET price = (SELECT s.price FROM services s WHERE s.id = appointments.service_id);
ALTER TABLE appointments ALTER COLUMN price SET NOT NULL;
ALTER TABLE appointments ADD COLUMN source VARCHAR(16) NOT NULL DEFAULT 'STAFF';
ALTER TABLE appointments ADD CONSTRAINT appointments_source_check CHECK (source IN ('STAFF', 'ONLINE'));

-- Barber schedule blocks (breaks, days off) ---------------------------------
CREATE TABLE schedule_blocks (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    barber_id UUID NOT NULL,
    starts_at TIMESTAMP NOT NULL,
    ends_at TIMESTAMP NOT NULL,
    reason VARCHAR(200),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (ends_at > starts_at),
    FOREIGN KEY (barber_id, tenant_id) REFERENCES barbers (id, tenant_id)
);

CREATE INDEX idx_schedule_blocks_barber ON schedule_blocks (tenant_id, barber_id, starts_at, ends_at);
