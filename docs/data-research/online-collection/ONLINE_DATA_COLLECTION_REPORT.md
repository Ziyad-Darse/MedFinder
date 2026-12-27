# MedFinder — Stage 3: Online Pharmacy & Medicine Data Collection Report

**Collection Date:** `2026-12-19`  
**Target City:** Addis Ababa, Ethiopia  
**Output Directory:** `docs/data-research/online-collection/`

---

## 1. Key Collection Metrics

| Metric | Count | Notes |
|---|---:|---|
| Total pharmacy POIs inspected (Stage 1/2 + live Overpass) | **210** | 63 Stage 1/2 + 147 additional Overpass POIs (42 existing OSM nodes matched live) |
| Total distinct branches in `pharmacies_online.csv` | **183** | 22 unnamed generic POIs & 5 border/outside-Addis POIs excluded into quality report |
| Pharmacies with latitude & longitude | **170 / 183** | 92.9% (all within Addis Ababa; 13 official/directory entries lack door GPS pins) |
| Pharmacies with usable address text | **183 / 183** | Mix of formal Woreda/Kebele (MFR), street/suburb (OSM), and landmark descriptions |
| Pharmacies with public contact info (phone, email, or website) | **42 / 183** | 39 with phone, 16 with email, 14 with website |
| Pharmacy-specific medicine/product listings (`pharmacy_medicine_listings.csv`) | **51** | 45 from Lima Pharmacy (`llms-full.txt`), 6 from The Super Pharmacy |
| Reference medicine catalog (`medicines_reference.csv`) | **103** | 91 EFDA 7th Ed EML + 4 EFDA eRIS + 8 academic paper references |
| Publicly displayed pharmacy prices (`pharmacy_prices.csv`) | **6** | All 6 from `thesuperpharmacy.com` (ETB, chain-wide storefront) |
| Explicit availability records (`pharmacy_availability.csv`) | **45** | 42 `in_stock` (`In Store`), 3 `out_of_stock` (`Out of Stock`) from Lima Pharmacy |

---

## 2. Files Created (`docs/data-research/online-collection/`)

1. [pharmacies_online.csv](./pharmacies_online.csv) — **183** Addis Ababa pharmacy branch rows.
2. [pharmacy_medicine_listings.csv](./pharmacy_medicine_listings.csv) — **51** pharmacy-specific product/medicine listings.
3. [medicines_reference.csv](./medicines_reference.csv) — **103** general reference medicine entries (separated from pharmacy stock).
4. [pharmacy_prices.csv](./pharmacy_prices.csv) — **6** publicly displayed ETB prices.
5. [pharmacy_availability.csv](./pharmacy_availability.csv) — **45** explicit stock status records (`in_stock` / `out_of_stock`).
6. [online_data_sources.csv](./online_data_sources.csv) — **8** data sources with access methods, licenses, attribution, and restrictions.
7. [collection_quality_report.csv](./collection_quality_report.csv) — **210** record-level verification & exclusion findings.

---

## 3. Sources and Licensing Summary

- **OpenStreetMap Overpass API (`ODbL 1.0`):** Strongest open source for pharmacy locations (`189` live POIs returned in Addis Ababa). Permits reuse with `© OpenStreetMap contributors` attribution and ODbL Share-Alike. Phone/hour tags remain sparse (`25` phones, `12` hours).
- **Lima Pharmacy (`https://www.limapharmacy.org.et/llms-full.txt`):** `robots.txt` explicitly allows `/llms.txt` and `/llms-full.txt`. Provided verified branch hours/phones, **45** explicit `In Store` / `Out of Stock` product listings, and the **91-item EFDA 7th Edition EML** reference table (no retail prices displayed).
- **The Super Pharmacy (`https://thesuperpharmacy.com/`):** `robots.txt` allows `/`; web search surfaced **6** public ETB prices, though React SPA pages lack branch-level stock quantities and ToS for bulk scraping is unverified.
- **Gishen Pharmacy & Droga Pharmacy:** Public websites confirm multi-branch networks and product categories, but individual prices/stock are inside mobile apps or require outreach permission.
- **MoH MFR (staging mirror) & EFDA eRIS:** Authoritative government registries, but bulk reuse requires Ministry/EFDA approval and MFR staging shows expired license dates.
- **YeneHealth:** Explicitly **excluded** because its Terms of Service (`2026-11-25`) prohibit copying or reuse.

---

## 4. Data Quality Limitations

1. **No exact stock quantities:** Zero public sources expose integer `quantity_available` counts.
2. **Sparse public pricing:** Only **6** public ETB prices were collected (single chain, branch unspecified).
3. **Sparse contact details:** **141 / 183** pharmacies lack phone/email/website data (mostly volunteer-mapped OSM nodes).
4. **Possible duplicates & border POIs:** Retained `osm:node/849597017` and `node/11011157206` (`182.6 m` apart in Akaki Kality) flagged `uncertain` for verification; `22` generic unnamed POIs and `5` border/outside POIs were excluded in `collection_quality_report.csv`.

---

## 5. Central Question: Can We Build a Useful MedFinder Experience from Publicly Available Online Data Alone?

**Partial yes — for discovery and reference only; NO for live price comparison and reservations.**

- **What public online data CAN support today:**
  - A **170-pin Addis Ababa pharmacy locator** (with sub-city/neighborhood and future distance/directions).
  - A **103-medicine EFDA-grounded reference catalog** for autocomplete/search suggestions.
  - Limited single-pharmacy availability hints (45 Lima Pharmacy items).
- **What public online data CANNOT support:**
  - **Cross-pharmacy price comparison** (requires prices for the *same* medicine across multiple pharmacies; public websites rarely publish comparable SKU prices).
  - **Exact stock counts & atomic reservations** (zero pharmacies publish live unit counts, and reservations require an authenticated `PHARMACY` account to approve/reject requests).

**Conclusion:** Public open data (especially OSM Overpass + EFDA EML) is valuable for bootstrapping **pharmacy discovery** and the **medicine catalog**, while **live prices, stock quantities, and reservations must come from onboarded pilot pharmacies** (starting with Lima Pharmacy, Gishen Pharmacy, and The Super Pharmacy).

---

## 6. Recommended Next Research Targets

1. **HDX `ethiopian-health-facilities.csv` (`CC BY 4.0`):** Parse locally to cross-check MoH P-coded health facilities and hospital pharmacies in Addis Ababa.
2. **EFDA eRIS Product Registry:** Seek EFDA permission/export for a broader Ethiopian registered brand-to-generic catalog.
3. **Pilot Pharmacy Onboarding:** Use the Stage 2 partnership package to obtain authorized 10–25 item live price/stock sheets from one pilot pharmacy.
