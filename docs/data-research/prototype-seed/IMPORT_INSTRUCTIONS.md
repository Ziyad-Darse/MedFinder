# MedFinder — Prototype Seed Import Instructions

> **Reminder:** Do **not** execute these steps until you are ready to modify your Supabase PostgreSQL database.

---

## 1. Migration Order

1. Ensure the base schema from [schema.sql](../../database-design/schema.sql) is already applied (`users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, `reservation_items`).
2. Apply the additive migration **once** (idempotent `IF NOT EXISTS` guards are included):
   - File: [001_add_prototype_seed_support.sql](../../database-design/migrations/001_add_prototype_seed_support.sql)
   - Run it in **Supabase SQL Editor** (or via JDBC) inside a transaction.

---

## 2. Required Environment Variables

Ensure `.env` in the repository root (or environment variables) defines:
- `DB_HOST`
- `DB_PORT` (default `5432`)
- `DB_NAME` (default `postgres`)
- `DB_USER`
- `DB_PASSWORD`
- `DB_SSLMODE=require`

*(Never commit `.env` or print credentials.)*

---

## 3. Running the Importer

From `C:\Users\ZIYAD\Desktop\MedFinder`:

```powershell
.\mvnw.cmd -q compile
$pgJar = "$env:USERPROFILE\.m2\repository\org\postgresql\postgresql\42.7.4\postgresql-42.7.4.jar"
$gsonJar = "$env:USERPROFILE\.m2\repository\com\google\code\gson\gson\2.11.0\gson-2.11.0.jar"
java -cp "target\classes;$pgJar;$gsonJar" com.medfinder.tool.PrototypeSeedImporter
```

*(Optional custom directory: pass the folder path as the first argument.)*

Expected output on first run:
- `pharmacies(ins=170, skip=0, fail=0)`
- `medicines(ins=40, skip=0, fail=0)` *(or fewer if some names already exist)*
- `inventory(ins=1700, skip=0, fail=0)`

Re-running the importer is safe: existing records are skipped (`ON CONFLICT DO NOTHING` / `external_id` lookup) without overwriting real pharmacies or accounts.

---

## 4. Verifying Import Results (Read-Only SQL)

```sql
SELECT is_prototype, COUNT(*) FROM users GROUP BY is_prototype;
SELECT is_prototype, COUNT(*) FROM pharmacies GROUP BY is_prototype;
SELECT is_prototype, COUNT(*) FROM medicines GROUP BY is_prototype;
SELECT is_estimated, COUNT(*) FROM inventory GROUP BY is_estimated;
```

---

## 5. Identifying & Rolling Back Prototype Records Safely

All prototype rows are explicitly flagged:
- `users.is_prototype = TRUE` (and `email LIKE 'proto.%@medfinder-prototype.invalid'`)
- `pharmacies.is_prototype = TRUE`
- `medicines.is_prototype = TRUE`
- `inventory.is_estimated = TRUE`

> **Warning:** Because `reservations.pharmacy_id` uses `ON DELETE RESTRICT`, any test reservations created against prototype pharmacies must be removed before deleting prototype pharmacies. **This rollback permanently deletes test reservations associated with prototype pharmacies; only run it when those test reservation records are safe to discard.** Genuine customer accounts, genuine pharmacies, genuine inventory, and reservations on genuine pharmacies are preserved.

### 5.1 Pre-Deletion Verification Queries (Read-Only)

Run these queries first to confirm exactly which prototype records (and any test reservations on prototype pharmacies) will be deleted:

```sql
SELECT COUNT(*) AS prototype_users      FROM users      WHERE is_prototype = TRUE;
SELECT COUNT(*) AS prototype_pharmacies FROM pharmacies WHERE is_prototype = TRUE;
SELECT COUNT(*) AS prototype_medicines  FROM medicines  WHERE is_prototype = TRUE;
SELECT COUNT(*) AS prototype_inventory
FROM inventory i
JOIN pharmacies p ON p.pharmacy_id = i.pharmacy_id
WHERE p.is_prototype = TRUE;

SELECT COUNT(*) AS prototype_reservations
FROM reservations r
JOIN pharmacies p ON p.pharmacy_id = r.pharmacy_id
WHERE p.is_prototype = TRUE;

SELECT COUNT(*) AS prototype_reservation_items
FROM reservation_items ri
JOIN reservations r ON r.reservation_id = ri.reservation_id
JOIN pharmacies p ON p.pharmacy_id = r.pharmacy_id
WHERE p.is_prototype = TRUE;
```

### 5.2 Transactional Rollback SQL

Execute inside a single transaction (if any statement fails, run `ROLLBACK;` so no partial deletion is committed):

```sql
BEGIN;

-- 1. Delete reservation_items linked to reservations for prototype pharmacies
DELETE FROM reservation_items
WHERE reservation_id IN (
    SELECT r.reservation_id
    FROM reservations r
    JOIN pharmacies p ON p.pharmacy_id = r.pharmacy_id
    WHERE p.is_prototype = TRUE
);

-- 2. Delete reservations referencing prototype pharmacies (required by ON DELETE RESTRICT)
DELETE FROM reservations
WHERE pharmacy_id IN (
    SELECT pharmacy_id
    FROM pharmacies
    WHERE is_prototype = TRUE
);

-- 3. Delete inventory belonging ONLY to prototype pharmacies (preserves genuine pharmacies)
DELETE FROM inventory
WHERE pharmacy_id IN (
    SELECT pharmacy_id
    FROM pharmacies
    WHERE is_prototype = TRUE
);

-- 4. Delete prototype pharmacies (no longer blocked by reservations or inventory)
DELETE FROM pharmacies
WHERE is_prototype = TRUE;

-- 5. Delete synthetic prototype users (never touches real customer or pharmacy accounts)
DELETE FROM users
WHERE is_prototype = TRUE;

-- 6. Delete prototype medicines only if not referenced by any remaining genuine inventory or reservation_items
DELETE FROM medicines m
WHERE m.is_prototype = TRUE
  AND NOT EXISTS (SELECT 1 FROM inventory i WHERE i.medicine_id = m.medicine_id)
  AND NOT EXISTS (SELECT 1 FROM reservation_items ri WHERE ri.medicine_id = m.medicine_id);

COMMIT;
```

### 5.3 Post-Deletion Verification Queries (Read-Only)

Confirm zero prototype records remain while genuine records are intact:

```sql
SELECT COUNT(*) AS remaining_prototype_users      FROM users      WHERE is_prototype = TRUE;
SELECT COUNT(*) AS remaining_prototype_pharmacies FROM pharmacies WHERE is_prototype = TRUE;
SELECT COUNT(*) AS remaining_estimated_inventory  FROM inventory  WHERE is_estimated = TRUE;
SELECT COUNT(*) AS remaining_genuine_users        FROM users      WHERE is_prototype = FALSE;
SELECT COUNT(*) AS remaining_genuine_pharmacies   FROM pharmacies WHERE is_prototype = FALSE;
```
