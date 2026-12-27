# MedFinder — Pharmacy Meeting Live Demonstration Script (5–10 Minutes)

**Goal:** Show a pharmacy manager how MedFinder works today using the actual mobile app, Java REST API, and Supabase database, while clearly distinguishing implemented features from planned features.

> **Before the meeting:** Start `ApiServer`, confirm `GET /api/health` returns `UP`, connect the demo Android phone with `adb reverse tcp:8080 tcp:8080` and `tcp:8081 tcp:8081`, and confirm Expo Go loads the Welcome screen cleanly. Have a clean demo Pharmacy account or be ready to register one.

---

## Minute 0:00–1:00 — Introduction & Welcome Screen
- **Show:** MedFinder **Welcome** screen (`Find Medicines Fast`).
- **Say:** *"MedFinder connects patients in Addis Ababa with pharmacies that have the medicine they need in stock. Patients can search, compare prices, and reserve stock; pharmacies control their own catalog, prices, stock counts, and reservation approvals."*

## Minute 1:00–2:30 — 1–3. Customer Login, Search & Availability
- **Action:** Tap **Browse as Customer** -> log in with the demo customer account -> open **Search Medicines** (or tap a category like **Painkiller**).
- **Show:** Search bar, **In-stock only** toggle, and medicine result cards showing pharmacy name, address, phone number, selling price, and `In Stock (<qty>)`. Tap **Compare Prices** if multiple pharmacies carry the medicine.
- **Say:** *"A customer searches by medicine name or category, filters out out-of-stock items, and sees which pharmacy has it and at what price. Before leaving home, they can tap **Reserve**."*
- **Action:** Tap **Reserve**, choose quantity `2`, point out `Estimated Total`, and tap **Submit Reservation**. Show the `PENDING` confirmation.

## Minute 2:30–3:30 — 4. Pharmacy Registration & Login
- **Action:** Return to Dashboard -> **Sign Out** -> tap **Sign In / Register** -> **Pharmacy** -> log in with the demo pharmacy account (and briefly point out **Register Pharmacy** to show the 8 onboarding fields: username, login email, password, pharmacy name, address, phone, public contact email, opening hours).
- **Show:** **Pharmacy Dashboard** with the live **Incoming Reservations** pending count badge (`1`).
- **Say:** *"Pharmacy accounts are completely separate from customer accounts. Right on the dashboard, your staff see how many pending reservations are waiting."*

## Minute 3:30–5:30 — 5–6. Adding Medicine & Updating Stock / Price
- **Action:** Tap **Inventory Overview** -> **+ Add Medicine to Inventory** -> search the shared catalog (or tap **+ Create New Medicine**), select an item, enter selling price and initial stock, and save. Back on **Pharmacy Inventory**, tap **Update Price** or **Update Stock** to demonstrate quick edits.
- **Show:** Updated price and exact stock quantity immediately reflected on the inventory card.
- **Say:** *"Your staff can add medicines from the shared catalog or create new entries, and update selling prices or exact stock counts in seconds."*

## Minute 5:30–7:00 — 7. Receiving and Managing a Reservation
- **Action:** Return to **Pharmacy Dashboard** -> tap **Incoming Reservations** -> open the `PENDING` reservation -> tap **Approve Reservation** -> confirm **APPROVE**. Then open **Inventory Overview** to show stock decreased by `2`.
- **Say:** *"When your staff approve a reservation, our Java backend locks the database row and deducts stock automatically so two customers cannot reserve the same last unit. Staff can also reject any request if needed."*

## Minute 7:00–8:00 — 8. Planned Location-Based Discovery (Future Feature)
- **Label Clearly as Planned:** *"Today, MedFinder displays each pharmacy's text address and phone number. In our next stage (**Planned Feature — Not Yet Implemented**), we will store verified branch GPS coordinates (`latitude` and `longitude`) in the database so customers can sort pharmacies by **distance** and open **map directions** directly to your branch."*

## Minute 8:00–9:00 — Wrap-Up & Pilot Ask
- **Say:** *"We are looking for one pharmacy to run a free 1–2 week pilot with 10–25 medicines and give us honest feedback. Would your branch be interested in trying this with us?"*
