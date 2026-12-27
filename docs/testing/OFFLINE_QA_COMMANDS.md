# Offline QA Commands

All commands below run strictly offline without production Supabase credentials, `.env` values, or database mutations.

## Requirements
- **Java:** JDK 22+ (`pom.xml` targets Java 25; pass `"-Dmaven.compiler.release=22"` on JDK 22).
- **Deno:** Any modern Deno 2.x release.
- **Node.js:** `>= 22.6` (Node 24 LTS recommended for native `.ts` type stripping in `node --test`).

## 1. Java Backend (Maven JUnit 5)
From the repository root:
```powershell
.\mvnw.cmd "-Dmaven.compiler.release=22" test
```
Expected behavior without `MEDFINDER_TEST_DB_*` variables:
- Ordinary unit tests run and pass.
- Database-backed integration tests skip cleanly.
- If any `MEDFINDER_TEST_DB_*` variable is configured with an invalid/non-loopback target, `DatabaseConnectionTest` fails closed.

## 2. Supabase Edge Function (Deno Mocks)
From the repository root:
```powershell
deno test supabase/functions/medfinder-api/index.test.ts
```
Runs fully mocked with zero network or permission flags required.

## 3. Mobile Application (`mobile/`)
From `mobile/`:
```powershell
npx tsc --noEmit
npm test
node --test src/utils/nearbySearch.test.ts src/utils/authValidation.test.mjs src/utils/errorHandling.test.mjs
```
- `npm test` runs scoped Vitest (`vitest run src/services/apiConfig.test.ts`).
- `errorHandling.test.mjs` imports the pure RN-free helper `./apiErrors.ts` directly (never `apiClient.ts`, which imports `react-native`).
