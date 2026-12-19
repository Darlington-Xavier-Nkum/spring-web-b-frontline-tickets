CREATE SEQUENCE IF NOT EXISTS event_ids START WITH 3;
CREATE SEQUENCE IF NOT EXISTS type_ids START WITH 4;

CREATE TABLE IF NOT EXISTS events (
    id BIGINT PRIMARY KEY, name VARCHAR NOT NULL, venue VARCHAR NOT NULL,
    starts_at TIMESTAMP(9) NOT NULL
);
CREATE TABLE IF NOT EXISTS ticket_types (
    id BIGINT PRIMARY KEY, event_id BIGINT NOT NULL, name VARCHAR NOT NULL,
    price VARCHAR NOT NULL, capacity INT NOT NULL
);
CREATE TABLE IF NOT EXISTS claims (
    id UUID PRIMARY KEY, purchase_key UUID UNIQUE NOT NULL, buyer_reference VARCHAR NOT NULL,
    issued_at TIMESTAMP(9) WITH TIME ZONE NOT NULL, event_id BIGINT NOT NULL,
    event_name VARCHAR NOT NULL, venue VARCHAR NOT NULL, starts_at TIMESTAMP(9) NOT NULL,
    ticket_type_id BIGINT NOT NULL, category_name VARCHAR NOT NULL, price VARCHAR NOT NULL
);
CREATE INDEX IF NOT EXISTS claims_by_type ON claims(ticket_type_id);

-- Seed the catalogue once, including when a later startup finds it empty by design.
CREATE TABLE IF NOT EXISTS catalogue_init (id INT PRIMARY KEY);
SET AUTOCOMMIT FALSE;
INSERT INTO events SELECT 1, 'Highlife Night', 'Accra Arena', TIMESTAMP '2026-12-19 20:00:00'
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO events SELECT 2, 'Tech in Kumasi', 'Kumasi City Hall', TIMESTAMP '2027-01-23 09:00:00'
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO ticket_types SELECT 1, 1, 'General admission', '150.00', 500
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO ticket_types SELECT 2, 1, 'Early bird', '100.00', 50
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
INSERT INTO ticket_types SELECT 3, 2, 'Conference pass', '300.00', 5
WHERE NOT EXISTS (SELECT 1 FROM catalogue_init);
MERGE INTO catalogue_init KEY(id) VALUES (1);
COMMIT;
SET AUTOCOMMIT TRUE;
