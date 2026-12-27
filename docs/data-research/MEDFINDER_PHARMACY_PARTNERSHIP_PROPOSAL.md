# MedFinder — Pharmacy Partnership & Pilot Proposal

**Prepared by:** MedFinder Project Team (Shaggar Institute of Technology)  
**Target Region:** Addis Ababa, Ethiopia  
**Status:** Pilot Outreach Proposal (No active commercial agreements yet)

---

## 1. What Is MedFinder?

MedFinder is a mobile-first medicine availability, price comparison, and reservation platform built with a **Java REST API**, **Supabase PostgreSQL**, and a **React Native (Expo)** Android/mobile application. It connects patients searching for medicines with participating pharmacies that have those medicines in stock.

---

## 2. The Problem We Address

- **For Customers:** Patients often visit multiple pharmacies across Addis Ababa to find a specific medicine or compare prices, wasting time and transport costs when items are out of stock.
- **For Pharmacies:** Pharmacy staff spend time answering repetitive availability calls, while customers who cannot confirm stock beforehand may never visit the branch.

---

## 3. How MedFinder Works Today (Implemented Features)

1. **Medicine Search & Availability:** Customers search medicines by name or category (`Painkiller`, `Antibiotic`, `Vitamin`, `Antihistamine`, `Other`), filter by **in-stock only**, and compare prices across participating pharmacies sorted from lowest to highest.
2. **Pharmacy Inventory Management:** Authenticated pharmacy accounts search or add entries in the shared medicine catalog, set their branch's selling price and available stock quantity, update prices or exact stock counts, and remove items from their branch listing.
3. **Reservation Requests:** Customers submit a `PENDING` reservation for a specific medicine and quantity at a chosen pharmacy. Pharmacy staff review incoming reservations in the app and **Approve** (which atomically deducts stock on the backend) or **Reject** them; customers can also cancel `PENDING` reservations.
4. **Planned Future Features (Not Yet Implemented):** Distance calculations, map directions using branch GPS coordinates, and automated multi-branch POS/ERP synchronization.

---

## 4. Candidate Pharmacy Assessment Summary

Based on our research review ([PHARMACY_DATA_ASSESSMENT.md](./PHARMACY_DATA_ASSESSMENT.md)), three Addis Ababa pharmacies were evaluated as initial pilot candidates (none have agreed to participate yet):

| Candidate | Verified Details | Unverified / Missing Details | Pilot Suitability |
|---|---|---|---|
| **Lima Pharmacy** | Official site (`limapharmacy.org.et`), phone (`+251 968 583 605`), relocated Addis Ababa GPS pin (`9.0225057, 38.8546262`), hours (`Mo-Sa 08:00-22:00`). | Public email not listed; exact street/house number not stated on relocation post. | **Strongest first single-branch pilot** — verified contact & GPS, single decision-maker, walk-in pharmacy with digital presence. |
| **Gishen Pharmacy** | Official site (`gishenpharmacy.org`), B2B email (`b2b@gishenpharmacy.org`), branch phones (`+251930033290`, `3292`, `2175`, `3291`, `+251935998678`), 9 branches claimed. | Door GPS pins for Bole/Jemo/CMC Michael unconfirmed; Bole alt phone (`0930106448`) & Piassa branch status unconfirmed. | **Strongest multi-branch pilot** — dedicated B2B inbox and active online-ordering waitlist. |
| **The Super Pharmacy** | Official site (`thesuperpharmacy.com`), email (`1stsuperpharmacy@gmail.com`), phone (`+251 902 857 777`), 3 Addis branches listed. | Branch-specific phones, Adey Ababa/Lideta hours, and door GPS pins unconfirmed; public stock counts not shown. | **Strong catalog pilot** — already maintains structured digital SKUs and ETB prices. |

---

## 5. Potential Benefits for a Pilot Pharmacy

- **Visibility of Available Stock:** Customers searching for listed medicines can see your pharmacy's current availability and price without calling first.
- **Structured Reservation Requests:** Incoming requests arrive organized in one queue (`PENDING` -> `APPROVED` / `REJECTED`) with exact quantities.
- **Full Control Over Pricing & Stock:** Your staff control which medicines are listed, their selling prices, and when to approve or reject any reservation.
- **Early Product Input:** As a pilot partner, your feedback directly shapes future features (such as distance display, directions, and bulk inventory import).

*(Note: MedFinder does not guarantee increased sales, customer volume, or commercial revenue during this pilot.)*

---

## 6. Pilot Expectations & Responsibilities

### What We Ask from a Pilot Pharmacy
- Designate one authorized pharmacy representative.
- Provide verified branch details and an initial list of **10–25 common medicines** (name, price, and current stock) for pilot testing, with written permission to display them inside the MedFinder test environment.
- Update stock or prices during the pilot window (or test approving/rejecting sample reservations) and share brief feedback on usability.

### What MedFinder Provides
- Setup and onboarding support for your Pharmacy account.
- A live 5–10 minute walkthrough for your staff.
- Direct technical support during the pilot and zero software fees during the academic/pilot phase.

### Data Privacy, Accuracy & Commercial Terms
- **Stock Accuracy:** The pharmacy remains responsible for ensuring displayed prices and stock quantities are accurate and honoring or promptly rejecting reservation requests.
- **Data Privacy:** MedFinder collects only public business contact details and authorized inventory data—no personal customer health records or private manager IDs are published.
- **Future Commercial Terms:** Pricing, revenue-sharing, or formal service agreements are **not** part of this initial pilot and remain topics for future discussion if both parties decide to expand.

---

## 7. Pilot Structure & Future Expansion

1. **Phase 1 (1–2 Weeks, Single Branch):** Onboard 1 branch with 10–25 medicines, test search/reservation workflows with MedFinder team members, and collect staff feedback.
2. **Future Expansion (Post-Pilot):** If the pilot succeeds and both parties agree, expand to additional branches, add GPS-based distance/directions, and explore bulk catalog/CSV import workflows.
