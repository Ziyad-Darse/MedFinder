# MedFinder — Prototype Seed Dataset (`docs/data-research/prototype-seed/`)

This folder contains a **clearly labeled prototype dataset** built by combining **real Addis Ababa pharmacy locations and coordinates** with **EFDA essential medicines** and **simulated ETB prices / stock quantities** for academic prototyping and demonstrations.

> **Important Disclosure:** Real pharmacy names, addresses, and GPS coordinates come from `docs/data-research/online-collection/pharmacies_online.csv` (OpenStreetMap ODbL 1.0 / MoH MFR / Lima Pharmacy). Any missing phone numbers, emails, opening hours, ETB prices, and stock quantities are **`PROTOTYPE_ESTIMATE`** values and **must not be presented as real live pharmacy inventory**.

---

## Files

| File | Rows | Real Data | Prototype-Estimated Data |
|---|---:|---|---|
| [pharmacies_prototype.csv](./pharmacies_prototype.csv) | **170** | Real names, addresses, sub-cities/neighborhoods, `latitude`, `longitude`, and existing real phones/emails/hours | Missing phones (`+25111550xxxx`), demo emails (`*.medfinder-prototype.local`), and default hours (`Mo-Sa 08:00-20:00`) flagged via `phone_origin`, `email_origin`, `hours_origin` |
| [medicines_prototype.csv](./medicines_prototype.csv) | **40** | Real EFDA 7th Edition EML generic names, strengths, dosage forms, and categories | Mapped to MedFinder's 5 UI categories (`Painkiller`, `Antibiotic`, `Vitamin`, `Antihistamine`, `Other`) |
| [inventory_prototype.csv](./inventory_prototype.csv) | **1,700** | Links real pharmacy IDs to real EFDA medicine codes (10 items per pharmacy) | `price_etb` (estimated ETB with ±15% cross-pharmacy variation) and `quantity_available` (`0` for ~10% out-of-stock testing, else `4–60`), flagged `data_origin=PROTOTYPE_ESTIMATE` |

---

## Next Step Before Importing into Supabase

1. `docs/database-design/schema.sql` (`pharmacies` table) does **not** yet have `latitude` and `longitude` columns. Add `latitude DOUBLE PRECISION` and `longitude DOUBLE PRECISION` (plus an optional `is_prototype BOOLEAN DEFAULT TRUE` flag) to `pharmacies` before importing coordinates.
2. Each row in `pharmacies` also requires a corresponding `PHARMACY` account in `users` (`user_id` FK).
