# Prototype Seed Dataset Status

This document supersedes earlier "Next Step" notes in `PROTOTYPE_SEED_README.md` and `IMPORT_INSTRUCTIONS.md` by summarizing the current status of the prototype schema and seed data.

## Current Schema & Data Status

- **Coordinate and prototype metadata columns:** Defined in `docs/database-design/schema.sql` and `docs/database-design/migrations/001_add_prototype_seed_support.sql`:
  - `users.is_prototype`
  - `pharmacies.latitude`, `pharmacies.longitude`, `pharmacies.secondary_phone`, `pharmacies.source_url`, `pharmacies.external_id`, `pharmacies.is_prototype`
  - `medicines.external_code`, `medicines.is_prototype`
  - `inventory.is_estimated`, `inventory.generated_at`
- **Prototype dataset scope:**
  - `170` geocoded Addis Ababa pharmacies (`pharmacies_prototype.csv`)
  - `40` medicines (`medicines_prototype.csv`)
  - `1,700` simulated inventory entries (`inventory_prototype.csv`)

## Important Data Disclosures

1. **Real coordinates, simulated inventory:** Pharmacy coordinates are real geocoded locations used to demonstrate Haversine radius search and external Google Maps directions. Medicine prices and stock quantities are **simulated estimates** (`is_estimated = TRUE`, `is_prototype = TRUE`) and do **not** represent verified real-time pharmacy inventory.
2. **Prototype accounts blocked from login:** Synthetic prototype pharmacy accounts (`is_prototype = TRUE`) cannot authenticate via `/api/auth/login` in either backend.
3. **Newly registered pharmacies:** `PharmacyRegisterScreen` and `rpc_register_pharmacy` do not yet capture `latitude`/`longitude`, so newly registered pharmacies have `NULL` coordinates and do not appear in GPS radius searches until coordinates are added in a future release.
4. **UI disclosure:** `MedicineResultCard` explicitly displays **Estimated price & estimated stock (prototype data)** and a short disclaimer reminding users to verify prices and availability directly with the pharmacy.
