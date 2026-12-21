# MedFinder — Independent Review of Pharmacy Research Data

**Overall Assessment:** **`NOT READY FOR DATABASE IMPORT`**

---

## 1. Executive Summary

An independent inspection of the six Gemini-generated CSV datasets pasted into this session (`pharmacies_final.csv`, `medicines_final.csv`, `pharmacy_inventory_final.csv`, `data_sources_final.csv`, `pharmacy_partnership_candidates.csv`, and `pharmacy_data_quality_report.csv`) against the existing MedFinder PostgreSQL schema ([docs/database-design/schema.sql](../database-design/schema.sql)) shows that the data is **useful as an outreach and reference starting point, but NOT ready for direct database import**.

Key findings:
- **Zero inventory data:** `pharmacy_inventory_final.csv` contains **0 data rows** (header only). No medicine prices, quantities, or stock statuses exist for any pharmacy.
- **General catalog only:** `medicines_final.csv` contains only **12** reference medicines (4 EFDA, 8 academic papers) and does not represent actual pharmacy stock.
- **Incomplete pharmacy records:** Of **63** pharmacy records in `pharmacies_final.csv`, **50** have Addis Ababa coordinates, **24** have phone numbers, **13** have emails, **14** have opening hours, and **only 1** record has all required `pharmacies` fields plus coordinates.
- **Schema incompatibilities:** `schema.sql` requires `user_id` (linked to a `PHARMACY` account in `users`), `phone_number`, `email`, and `opening_hours` (`NOT NULL`), and currently **lacks `latitude` and `longitude` columns** for distance/directions features.
- **Licensing & verification caveats:** All 6 `verified` MFR records come from a staging mirror (`mfr-public-dev.dh.moh.gov.et`) with expired license dates on record, and bulk reuse requires MoH approval; several commercial/website sources forbid scraping.

---

## 2. Files Found and Inspected

### Workspace Scan
A full recursive scan of `C:\Users\ZIYAD\Desktop\MedFinder` (excluding `node_modules`, `target`, `.git`, `.expo`) found **no `.csv` files saved on disk**. The six datasets evaluated in this report were inspected directly from the CSV payloads provided in the conversation, alongside the project's existing schema and documentation:

| Source Inspected | Location / Format | Records | Purpose |
|---|---|---|---|
| `pharmacies_final.csv` | Provided in session | 63 data rows | Addis Ababa pharmacy directory |
| `medicines_final.csv` | Provided in session | 12 data rows | Reference medicine catalog |
| `pharmacy_inventory_final.csv` | Provided in session | 0 data rows (header only) | Pharmacy stock & prices (empty) |
| `data_sources_final.csv` | Provided in session | 21 data rows | Source & license registry |
| `pharmacy_partnership_candidates.csv` | Provided in session | 12 data rows | Pilot outreach candidates |
| `pharmacy_data_quality_report.csv` | Provided in session | 68 data rows | Audit log (63 included + 5 excluded) |
| `schema.sql` | [docs/database-design/schema.sql](../database-design/schema.sql) | 7 tables | MedFinder PostgreSQL 17 schema |

---

## 3. Pharmacy Dataset Assessment (`pharmacies_final.csv` & `pharmacy_data_quality_report.csv`)

### Quantitative Summary
| Metric | Count | Notes |
|---|---:|---|
| Total rows in `pharmacies_final.csv` | **63** | 5 additional rows were excluded in `pharmacy_data_quality_report.csv` (68 total audited) |
| Genuinely unique branches | **61–62** | 32 `unique`, 27 `distinct_branch`, 2 `unique_adj_*`; 2 rows (`node/849597017` & `node/11011157206`, 182.6 m apart) are `possible_dup_182.6m` |
| Records with non-empty `address` | **63 / 63** | Mostly landmark/neighborhood descriptions (`Near ...`), not verified street numbers |
| Records with `latitude` & `longitude` | **50 / 63** | `13` missing coordinates (`mfr:1057573`, 7 `official:*`, 4 `dir:*`, 1 `official:girum`) |
| Records with `phone` | **24 / 63** | `39` missing phone numbers |
| Records with `email` | **13 / 63** | `50` missing email addresses |
| Records with `website` | **13 / 63** | Chain/hospital/independent sites |
| Records with `opening_hours` | **14 / 63** | `49` missing opening hours |
| Records with all 5 `schema.sql` `NOT NULL` text fields | **6 / 63** | `addismap:p-240166`, `official:gishen-bole/jemo/cmc-michael`, `official:thesuperpharmacy-bole-dh-geda`, `dir:nordic-medical-centre-pharmacy` |
| Records with all 5 `NOT NULL` fields **+ coordinates** | **1 / 63** | Only `addismap:p-240166` (Gishen Pharmacy, Stadium) |

### Coordinate Quality Check
- All **50** coordinate pairs fall within Addis Ababa (`latitude`: `8.89781` to `9.06533`, `longitude`: `38.69337` to `38.87714`).
- None are generic city-center placeholders; however, **44** come from OSM mirrors (`osm:node/*` and `addismap:*`) rather than raw Overpass verification or GPS door checks.

### Verification Breakdown & Evidence Tiers
| Category | Count | Details |
|---|---:|---|
| **Independently verified** | **6** | 5 `mfr:*` records (from MoH staging mirror `mfr-public-dev.dh.moh.gov.et`, all showing **expired license dates** `2024-09-04` to `2026-04-08`) + `official:lima-pharmacy` (official relocation page + GPS pin). |
| **OSM / Directory / Unconfirmed chain** | **50** (`partially_verified`) | 40 `osm:node/*` + 2 `addismap:*` (OSM mirrors without direct live confirmation), 6 `official:*` (missing coordinates or shared central phone), 2 `dir:*`. |
| **Uncertain / Conflicting** | **7** (`uncertain`) | `osm:node/849597017` & `11011157206` (possible duplicate), `osm:node/7083540712` (`"Kelela Pharmasy"` typo), `osm:node/9773295820` (`kenemapuplicpharmacy@gmail.com` typo + phone conflict), `osm:node/13997966204` (`"Abel"` truncated name), `dir:bellema-pharmacy-bole` (masked phone), `dir:bellema-pharmacy-2` (single Yandex listing). |
| **Excluded in quality report** | **5** (not in `pharmacies_final.csv`) | 3 wrong city (`Aweday/Haramaya`, `Tepi`, `10.867742, 38.272686`), 1 border (`Burayu`), 1 unnamed POI (`node/2424543946`). |

### Operating Status Support
- In `pharmacy_data_quality_report.csv` (68 rows), **41** are marked `uncertain`, **4** `n/a`, and **23** have some evidence (`active (chain)`, `operational (MFR tag)`, `listed`, `recent_osm_v2`, `active (Dec 2026 post)`, `active (e-comm)`, `active (hospital)`).

---

## 4. Medicine Catalog Assessment (`medicines_final.csv`)

- **Total records:** **12** medicines.
- **Naming, strengths & dosage forms:** Names, generic names, strengths (`150 mg`, `400 mg`, `120 mg/5 ml`, `10 mg`, `20 mg`, `81 mg`, `100 mg`, `75 mg`), and dosage forms (`Tablet`, `Capsule`, `Suspension`, `Film-coated tablet`, `Dispersible tablet`) are consistent and well-structured.
- **Field completeness:**
  - `generic_name`, `active_ingredient`, `strength`, `dosage_form`: **12 / 12**
  - `brand_name`: **3 / 12** (`Bactofix 400`, `Urysoren-10`, `Avlocan-400`)
  - `manufacturer`: **3 / 12** (all EFDA entries)
  - `package_size`: **2 / 12**
  - `category`: **0 / 12** (column does not exist in `medicines_final.csv`)
- **Credibility:** 4 entries cite EFDA eRIS (`3 verified`, `1 partially_verified`); 8 entries (`partially_verified`) cite peer-reviewed availability studies (PMC11575127, ResearchGate 387862892).
- **Critical distinction:** This is **only a 12-item general reference catalog**. It does **not** indicate which pharmacies stock these medicines, at what price, or in what quantity.

---

## 5. Pharmacy Inventory Assessment (`pharmacy_inventory_final.csv`)

- **Record count:** **0 data rows** (only the header `pharmacy_id,medicine_id,price,currency,available_quantity,availability_status,last_updated,source,verification_status`).
- **Prices, quantities & freshness:** None present. No pharmacy-to-medicine stock links, prices, or update timestamps exist in the research data.
- **Conclusion:** Live inventory **cannot** be populated from these files; it must come from participating pharmacies (via the MedFinder Pharmacy Inventory UI or direct partner data feeds).

---

## 6. Data Sources and Licensing Assessment (`data_sources_final.csv`)

21 source entries were reviewed:

| License / Reuse Status | Sources | MedFinder Student Project Usability |
|---|---|---|
| **Open — Usable with attribution** (`CC BY 4.0`) | `Ethiopia - Health Facilities (3iS / MoH Ethiopia, HDX)` | **Yes**, with attribution (`3iS & MoH Ethiopia`); raw CSV not yet parsed here. |
| **Open — Usable with attribution + Share-Alike** (`ODbL 1.0` / `ODbL`) | `HOTOSM Health Facilities`, `Ethiopia Healthsites`, `OpenStreetMap / Overpass API`, `Map.et / AddisMap / Mapcarta` (OSM extract only) | **Yes**, if crediting `© OpenStreetMap contributors` and respecting ODbL Share-Alike; do not scrape mirror UIs. |
| **Intergovernmental / Aggregate only** | `WHO Health Indicators for Ethiopia (HDX)` | Not useful for pharmacy POIs (aggregate indicators only). |
| **Government — Approval required / Unclear** | `MoH Master Facility Register (MFR)`, `EFDA eRIS Registered Products`, `Ethiopian EML (7th Ed)` | **Pending approval** for bulk/API MFR reuse; verify EFDA terms before automated reuse. |
| **Copyrighted — Permission required (Outreach only)** | `Gishen Pharmacy`, `Droga Pharmacy`, `The Super Pharmacy`, `Lima Pharmacy`, `Girum Hospital Pharmacy` | **Do not scrape**; use only for manual B2B outreach and obtain written consent before publishing catalogs/prices. |
| **Proprietary / Paid / Unclear — Do not scrape** | `Medanit`, `Tena`, `AddisPages / Hulunem / Bekur / HahuZon / 2merkato`, `Koroso`, `Aksion Directory` | **Outreach reference only** (or paid license for Aksion). |
| **Explicitly Prohibited / Unusable** | `YeneHealth Pharmacy` (ToS prohibits reuse), `Medical Telegram Warehouse ETL repos` (unverified rights/legal risk), `yabtesfu/EthioMeds-Finder` (fictional seed data) | **Do NOT use data.** |

---

## 7. Partnership Candidate Assessment (`pharmacy_partnership_candidates.csv`)

- **Total candidates:** **12** pharmacy chains/facilities (Tier 1: 4, Tier 2: 5, Tier 3: 3).
- **Participation status:** **0 pharmacies have agreed to participate.** All 12 are uncontacted outreach prospects.
- **Top 3 realistic pharmacies to approach first:**
  1. **Gishen Pharmacy** (`Tier 1`) — Claims 9 branches (3 open 24/7, 7 delivery hubs), has a dedicated `b2b@gishenpharmacy.org` inbox and branch phones, and is actively building an online ordering/B2B waitlist for 500+ medicines.
  2. **The Super Pharmacy** (`Tier 1`) — 3 Addis Ababa branches (`+251 902 857 777`, `1stsuperpharmacy@gmail.com`) with an existing live e-commerce catalog and ETB pricing, making inventory onboarding straightforward.
  3. **Lima Pharmacy** (`Tier 2`) — Independent single branch (`+251 968 583 605`, `limapharmacy.org.et`) with an exact verified GPS pin (`9.0225057, 38.8546262`), published product pages, and fast decision-making compared to large public networks.

---

## 8. Database Compatibility Assessment (`schema.sql`)

| MedFinder Table | Required `NOT NULL` Columns | Compatibility with Research CSVs |
|---|---|---|
| `users` | `username`, `email`, `password_hash`, `role` | **Missing:** CSV pharmacies have no `users` login accounts. |
| `pharmacies` | `user_id` (FK), `role`, `pharmacy_name`, `address`, `phone_number`, `email`, `opening_hours` | **Incompatible without changes:** 57/63 rows miss at least one `NOT NULL` column (`phone_number`, `email`, or `opening_hours`), and **`pharmacies` lacks `latitude` and `longitude` columns** needed for distance calculations and directions. |
| `medicines` | `medicine_name`, `description`, `category`, `manufacturer` | **Partially compatible:** `medicines_final.csv` has 12 valid names and 3 manufacturers, but lacks `category` (defaults to `''`) and splits `strength`/`dosage_form` (must be concatenated into `medicine_name` or `description` unless columns are added). |
| `inventory` | `pharmacy_id`, `medicine_id`, `price`, `quantity_available` | **Blocked:** `pharmacy_inventory_final.csv` has **0 rows**. |

---

## 9. Data Quality Problems and Risks

1. **Empty inventory:** Customers cannot search real availability or prices without actual pharmacy stock data.
2. **Missing required contact fields:** 39/63 pharmacies lack phone numbers, 50/63 lack emails, and 49/63 lack opening hours.
3. **Expired MFR licenses & staging URL:** All 6 MFR entries come from `mfr-public-dev.dh.moh.gov.et` with expired license dates (`2024`–`2026-04-08`)—must be re-verified against live MFR or directly with each pharmacy.
4. **Unverified OSM mirror pins & duplicates:** 41 rows have `uncertain` operating status, 2 Akaki Kality Kenema nodes are 182.6 m apart (`possible_dup_182.6m`), and 2 records have likely typos (`"Kelela Pharmasy"`, `kenemapuplicpharmacy@gmail.com`).
5. **Licensing risk:** Scraping copyrighted pharmacy websites, `YeneHealth`, or Telegram datasets would violate terms/copyright.

---

## 10. Recommended Next Steps

1. **Do not import these CSVs as-is into Supabase.** Keep `pharmacies_final.csv` and `pharmacy_partnership_candidates.csv` strictly as an outreach/reference list.
2. **Save the CSV files under `docs/data-research/raw/`** (if you want them versioned in the repo) with ODbL attribution noted for OSM-derived coordinates.
3. **Extend `pharmacies` schema (future stage)** with nullable `latitude DOUBLE PRECISION`, `longitude DOUBLE PRECISION`, and `sub_city` / `neighborhood` columns when implementing distance/directions.
4. **Conduct manual pilot outreach** to **Gishen Pharmacy**, **The Super Pharmacy**, and **Lima Pharmacy** to onboard real accounts via MedFinder's Pharmacy Registration & Inventory screens.
5. **For academic demos**, continue using clearly labeled demo/test accounts rather than unverified directory listings or invented prices.

---

## Final Conclusion

**`NOT READY FOR DATABASE IMPORT`**

The research package provides a helpful starting list of 63 Addis Ababa pharmacy leads and 12 reference medicines, but **0 inventory records**, **missing `NOT NULL` pharmacy fields (`phone`, `email`, `opening_hours`, `user_id`)**, **missing `latitude`/`longitude` columns in `schema.sql`**, and **unverified/expired directory entries** prevent safe database import.
