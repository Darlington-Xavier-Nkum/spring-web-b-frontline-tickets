CREATE SEQUENCE IF NOT EXISTS event_ids START WITH 3;
CREATE SEQUENCE IF NOT EXISTS type_ids START WITH 4;

CREATE TABLE IF NOT EXISTS events (
    id BIGINT PRIMARY KEY, name VARCHAR NOT NULL, venue VARCHAR NOT NULL,
    starts_at TIMESTAMP(9) NOT NULL
);
CREATE TABLE IF NOT EXISTS ticket_types (
    id BIGINT PRIMARY KEY, event_id BIGINT NOT NULL, name VARCHAR NOT NULL,
    price DECFLOAT NOT NULL, capacity INT NOT NULL
);
CREATE TABLE IF NOT EXISTS claims (
    id UUID PRIMARY KEY, purchase_key UUID UNIQUE NOT NULL, buyer_reference VARCHAR NOT NULL,
    issued_at TIMESTAMP(9) WITH TIME ZONE NOT NULL, event_id BIGINT NOT NULL,
    event_name VARCHAR NOT NULL, venue VARCHAR NOT NULL, starts_at TIMESTAMP(9) NOT NULL,
    ticket_type_id BIGINT NOT NULL, category_name VARCHAR NOT NULL, price DECFLOAT NOT NULL
);
CREATE INDEX IF NOT EXISTS claims_by_type ON claims(ticket_type_id);

-- Upgrade catalogues created before numeric prices and stored issue counts.
EXECUTE IMMEDIATE CASE WHEN EXISTS (
    SELECT 1 FROM information_schema.columns WHERE table_schema = CURRENT_SCHEMA
    AND table_name = 'TICKET_TYPES' AND column_name = 'PRICE' AND data_type = 'CHARACTER VARYING'
) THEN 'ALTER TABLE ticket_types ALTER COLUMN price SET DATA TYPE DECFLOAT'
ELSE '' END;
EXECUTE IMMEDIATE CASE WHEN EXISTS (
    SELECT 1 FROM information_schema.columns WHERE table_schema = CURRENT_SCHEMA
    AND table_name = 'CLAIMS' AND column_name = 'PRICE' AND data_type = 'CHARACTER VARYING'
) THEN 'ALTER TABLE claims ALTER COLUMN price SET DATA TYPE DECFLOAT'
ELSE '' END;

ALTER TABLE ticket_types ADD COLUMN IF NOT EXISTS issued BIGINT;
UPDATE ticket_types t SET issued = (SELECT COUNT(*) FROM claims c WHERE c.ticket_type_id = t.id)
WHERE issued IS NULL;
ALTER TABLE ticket_types ALTER COLUMN issued SET DEFAULT 0;
ALTER TABLE ticket_types ALTER COLUMN issued SET NOT NULL;

CREATE TABLE IF NOT EXISTS issuance_lock (id INT PRIMARY KEY);
MERGE INTO issuance_lock KEY(id) VALUES (1);

-- Seed the catalogue once, including when a later startup finds it empty by design.
CREATE TABLE IF NOT EXISTS catalogue_init (id INT PRIMARY KEY);
SET AUTOCOMMIT FALSE;
INSERT INTO events SELECT 1, 'Highlife Night', 'Accra Arena', TIMESTAMP '2026-12-19 20:00:00'
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO events SELECT 2, 'Tech in Kumasi', 'Kumasi City Hall', TIMESTAMP '2027-01-23 09:00:00'
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO ticket_types (id, event_id, name, price, capacity) SELECT 1, 1, 'General admission', 150.00, 500
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO ticket_types (id, event_id, name, price, capacity) SELECT 2, 1, 'Early bird', 100.00, 50
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO ticket_types (id, event_id, name, price, capacity) SELECT 3, 2, 'Conference pass', 300.00, 5
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
MERGE INTO catalogue_init KEY(id) VALUES (1);
COMMIT;
SET AUTOCOMMIT TRUE;
