# Inventory UI QA Plan

> **Status:** Edge Function ownership/validation tests and mobile TypeScript checks are **PASS**. Updated loading/empty/retry UI states merged in PR `#19` have **not** been re-verified on a physical Android device in this cycle.

## Automated Coverage (Executed)
- `supabase/functions/medfinder-api/index.test.ts` (`deno test`):
  - Rejects negative price (`400`), non-integer stock (`400`), negative stock (`400`), invalid `medicineId` (`400`), and missing catalog medicine (`404`).
  - Blocks cross-pharmacy price/stock/delete mutations (`404` scoped to owned `pharmacyId`).
  - Blocks `CUSTOMER` role from inventory endpoints (`403`).
- `mobile/` `npx tsc --noEmit` confirms updated `PharmacyInventoryScreen.tsx` compiles with 0 errors.

## Manual UI Test Cases (Local Demo / Staging Only)
1. **Initial Load & Network Failure**
   - Confirm loading indicator displays with `"Loading pharmacy inventory..."` when list is empty.
   - When offline, confirm `ErrorBanner` renders amber `"Connection issue"` styling and the empty state card shows `"Retry"` with busy spinner while retrying.
2. **Local Filter & Clear Filter**
   - Type a non-matching term; verify `"No Matching Inventory"` displays with `"Clear Filter"` button.
   - Tap `"Clear Filter"` and confirm full list reappears immediately.
3. **Add / Edit Price / Edit Stock / Remove**
   - Add medicine from shared catalog, verify `popTo('PharmacyInventory')` back-stack returns cleanly.
   - Update price and exact stock quantity; verify `In Stock` / `Out of Stock` badge updates.
   - Remove item and verify confirmation dialog states shared catalog entry is preserved.
