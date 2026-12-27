-- Migration 001: Additive support for prototype seed dataset, pharmacy coordinates,
-- provenance metadata, and prototype account isolation.
-- Safe to run on existing MedFinder databases: preserves all existing records and constraints.

-- 1. Users: mark synthetic prototype accounts so normal login rejects them
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS is_prototype BOOLEAN NOT NULL DEFAULT FALSE;

-- 2. Pharmacies: add optional GPS coordinates, secondary phone, source URL, stable external_id, and prototype flag
ALTER TABLE pharmacies
    ADD COLUMN IF NOT EXISTS latitude        DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS longitude       DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS secondary_phone VARCHAR(60),
    ADD COLUMN IF NOT EXISTS source_url      TEXT,
    ADD COLUMN IF NOT EXISTS external_id     VARCHAR(100),
    ADD COLUMN IF NOT EXISTS is_prototype    BOOLEAN NOT NULL DEFAULT FALSE;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_pharmacies_latitude_range'
    ) THEN
        ALTER TABLE pharmacies
            ADD CONSTRAINT chk_pharmacies_latitude_range
            CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_pharmacies_longitude_range'
    ) THEN
        ALTER TABLE pharmacies
            ADD CONSTRAINT chk_pharmacies_longitude_range
            CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_pharmacies_external_id'
    ) THEN
        ALTER TABLE pharmacies
            ADD CONSTRAINT uq_pharmacies_external_id UNIQUE (external_id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_pharmacies_coords
    ON pharmacies (latitude, longitude)
    WHERE latitude IS NOT NULL AND longitude IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_pharmacies_is_prototype
    ON pharmacies (is_prototype);

-- 3. Medicines: add stable external_code and prototype flag
ALTER TABLE medicines
    ADD COLUMN IF NOT EXISTS external_code VARCHAR(100),
    ADD COLUMN IF NOT EXISTS is_prototype  BOOLEAN NOT NULL DEFAULT FALSE;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_medicines_external_code'
    ) THEN
        ALTER TABLE medicines
            ADD CONSTRAINT uq_medicines_external_code UNIQUE (external_code);
    END IF;
END $$;

-- 4. Inventory: track estimated prototype prices/stock and generation timestamp
ALTER TABLE inventory
    ADD COLUMN IF NOT EXISTS is_estimated BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS generated_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_inventory_is_estimated
    ON inventory (is_estimated);
