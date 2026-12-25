# MedFinder Stage M1 — Backup & Rollback Plan

**Supabase Project:** `tdiynosmwyymepalvvdn`  
**Verified Pre-M1 Backup:**
- **Filename:** `docs/supabase-migration/stage-m1/backups/medfinder_pre_m1_20261221_212015Z.dump`
- **Created (UTC):** `20261221_212015Z` (`2026-12-21 21:20:15 UTC`)
- **Tool Version:** `pg_dump (PostgreSQL) 17.12` (`--format=custom --schema=public --no-owner`, `PGSSLMODE=require`)
- **File Size:** `70,758` bytes
- **SHA-256 Checksum:** `4CB43F787D24F031C1E0323E03E224D0C505A89158B0089E7EFEA875B430F401`
- **Archive Verification (`pg_restore --list`):** Passed (`94` TOC entries, all `7` `TABLE DATA public` entries—`users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, `reservation_items`—plus `31` constraint/index entries).
- **Restore Test Status:** **Not performed** (archive readability and completeness verified via `pg_restore --list`; no separate isolated restore database was spun up).
- **Backup snapshot baseline (as recorded at capture):** `2` non-prototype users, `170` prototype users, `170` prototype pharmacies (`0` missing coords), `40` prototype medicines, `1,700` estimated inventory rows, `0` reservations, `0` reservation items.

---

## 1. Pre-Migration Backup Procedure (`pg_dump`)
Run from a secure local machine with PostgreSQL client tools (`pg_dump` 17):

```powershell
# Set PGPASSWORD in memory only (never commit or log)
$env:PGPASSWORD = "<db-password>"
pg_dump `
  --host="<DB_HOST>" `
  --port=5432 `
  --username="<DB_USER>" `
  --dbname=postgres `
  --format=custom `
  --no-owner `
  --no-acl `
  --file="medfinder_pre_m1_backup.dump"
Remove-Item Env:PGPASSWORD
```

---

## 2. Backup Verification
Before running any migration SQL:
1. Confirm the dump file is non-empty and list its table of contents:
   ```powershell
   pg_restore --list medfinder_pre_m1_backup.dump | Select-String "TABLE DATA"
   ```
2. Confirm all 7 tables (`users`, `customer_profiles`, `pharmacies`, `medicines`, `inventory`, `reservations`, `reservation_items`) appear in the archive.
3. *(Recommended)* Restore into a local or disposable test database and verify the latest documented baseline: `172` users (`170` prototype and `2` non-prototype), `2` customer profiles, `170` pharmacies, `40` medicines, `1,700` inventory rows, `0` reservations, and `0` reservation items. The earlier M1 database audit recorded `1` genuine user; the later M1 Step 7 and M2 Step 7B reports document `2` non-prototype users. This reconciles the reports without asserting a new live production verification.

---

## 3. Rollback Procedure for Stage M1 SQL (Preserves All 170/40/1,700 Records)
Because `002_rpc_functions` and `003_rls_policies` are **additive** (they do not alter table columns or rows), rolling them back leaves all 7 tables and all prototype/genuine records untouched:

```sql
-- NOT EXECUTED — Rollback script for Stage M1 RLS & RPCs
DROP POLICY IF EXISTS deny_all_users             ON public.users;
DROP POLICY IF EXISTS deny_all_customer_profiles ON public.customer_profiles;
DROP POLICY IF EXISTS deny_all_pharmacies        ON public.pharmacies;
DROP POLICY IF EXISTS deny_all_medicines         ON public.medicines;
DROP POLICY IF EXISTS deny_all_inventory         ON public.inventory;
DROP POLICY IF EXISTS deny_all_reservations      ON public.reservations;
DROP POLICY IF EXISTS deny_all_reservation_items ON public.reservation_items;

ALTER TABLE public.users             DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.customer_profiles DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.pharmacies        DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.medicines         DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.inventory         DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.reservations      DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.reservation_items DISABLE ROW LEVEL SECURITY;

DROP FUNCTION IF EXISTS public.rpc_register_customer(TEXT, TEXT, TEXT, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.rpc_register_pharmacy(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.rpc_create_reservation(INTEGER, INTEGER, JSONB);
DROP FUNCTION IF EXISTS public.rpc_approve_reservation(INTEGER, INTEGER);
DROP FUNCTION IF EXISTS public.rpc_reject_reservation(INTEGER, INTEGER);
DROP FUNCTION IF EXISTS public.rpc_cancel_reservation(INTEGER, INTEGER);
DROP FUNCTION IF EXISTS public.rpc_search_nearby_medicines(TEXT, DOUBLE PRECISION, DOUBLE PRECISION, DOUBLE PRECISION);
```

*(Note: Full `pg_restore` from `medfinder_pre_m1_backup.dump` is available if a catastrophic data recovery is ever needed.)*
