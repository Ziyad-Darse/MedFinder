-- MedFinder Read-Only Schema Verification Script
-- STRICTLY SELECT-ONLY: contains no DDL or DML mutations.
-- Run only against a local or staging PostgreSQL instance to verify schema parity.

-- 1. Verify expected tables exist in the public schema
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_name IN (
      'users',
      'customer_profiles',
      'pharmacies',
      'medicines',
      'inventory',
      'reservations',
      'reservation_items'
  )
ORDER BY table_name;

-- 2. Inspect prototype, estimate, and coordinate columns
SELECT table_name, column_name, data_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'public'
  AND (
      (table_name = 'users' AND column_name = 'is_prototype')
      OR (table_name = 'pharmacies' AND column_name IN ('latitude', 'longitude', 'secondary_phone', 'source_url', 'external_id', 'is_prototype'))
      OR (table_name = 'medicines' AND column_name IN ('external_code', 'is_prototype'))
      OR (table_name = 'inventory' AND column_name IN ('is_estimated', 'generated_at', 'updated_at'))
  )
ORDER BY table_name, column_name;

-- 3. Verify key constraints (composite role FKs, uniqueness, checks)
SELECT conrelid::regclass AS table_name, conname AS constraint_name, contype AS constraint_type
FROM pg_constraint
WHERE connamespace = 'public'::regnamespace
  AND conname IN (
      'uq_users_id_role',
      'fk_customer_profiles_user_role',
      'fk_pharmacies_user_role',
      'uq_inventory_pharmacy_medicine',
      'uq_reservation_items_res_med'
  )
ORDER BY table_name, conname;

-- 4. Verify expected indexes (including partial indexes)
SELECT tablename, indexname, indexdef
FROM pg_indexes
WHERE schemaname = 'public'
  AND indexname IN (
      'uq_users_username_lower',
      'uq_users_email_lower',
      'idx_pharmacies_coords',
      'idx_pharmacies_is_prototype',
      'idx_medicines_name_lower',
      'idx_medicines_category_lower',
      'idx_inventory_medicine_price',
      'idx_inventory_is_estimated',
      'idx_reservations_customer_id',
      'idx_reservations_pharmacy_status'
  )
ORDER BY tablename, indexname;
