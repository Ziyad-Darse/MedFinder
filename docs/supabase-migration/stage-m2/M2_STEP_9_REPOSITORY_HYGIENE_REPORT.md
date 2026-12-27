# MedFinder — Stage M2 Step 9: Repository Hygiene & GitHub Preparation Report

**Date:** 2026-12-24  
**Repository:** `Ziyad-Darse/MedFinder` (`C:\Users\ZIYAD\Desktop\MedFinder`)  
**Current Branch:** `dev`  
**Git Actions Performed:** None (only root `.gitignore` edited and this report created)

---

## 1. `.gitignore` Changes (`PASS`)
Updated root `.gitignore` (preserving all existing rules `*.class`, `bin/`, `out/`, `target/`, `.idea/`, `.vscode/`, `.env`) to add:
- `.env.*`
- `!.env.example`
- `!mobile/.env.example`
- `*.dump`
- `*.apk`
- `*.log`
- `supabase/.temp/`
- `docs/supabase-migration/stage-m1/backups/`

## 2. Backup & Environment-File Protection Verification (`PASS`)
Verified via `git check-ignore -v`:
- `.env` → **IGNORED** (`.gitignore:7`)
- `.env.local` → **IGNORED** (`.gitignore:8`)
- `docs/supabase-migration/stage-m1/backups/medfinder_pre_m1_20261221_212015Z.dump` → **IGNORED** (`.gitignore:15`)
- `supabase/.temp/linked-project.json` → **IGNORED** (`.gitignore:14`)
- `*.apk` (`test.apk`) → **IGNORED** (`.gitignore:12`)
- `.env.example`, `mobile/.env.example`, `supabase/functions/medfinder-api/index.ts`, and `docs/supabase-migration/stage-m1/002_rpc_functions_DRAFT_NOT_EXECUTED.sql` → **NOT IGNORED** (trackable).
- Existing backup dump (`medfinder_pre_m1_20261221_212015Z.dump`) remains intact on disk.

## 3. Untracked File Investigation (`PARTIAL`)
- **`lake-tana-simulation/`** (`12` files: `index.html`, `main.css`, `boats.js`, `charts.js`, `hyacinth.js`, `main.js`, `models.js`, `scene.js`, `terrain.js`, `textures.js`, `ui.js`, `water.js`): Unrelated 3D Three.js Lake Tana water hyacinth simulation project. MedFinder has zero dependency on it. **Recommendation:** Move outside `C:\Users\ZIYAD\Desktop\MedFinder` before committing `dev`.
- **`mvnwDebug` (`1,027` B) & `mvnwDebug.cmd` (`1,349` B):** Standard Maven Wrapper debug companion scripts alongside `mvnw`/`mvnw.cmd`. **Recommendation:** Retain/commit alongside `mvnw` or remove if unused.

## 4. Pending Source & Documentation Changes Classification
- **Required for Completed Migration:**
  - `mobile/app.json` (modified: Android location permissions & EAS projectId)
  - `mobile/eas.json` (modified: `preview` & `production` `EXPO_PUBLIC_API_URL` pointing to `medfinder-api`)
  - `mobile/src/services/apiClient.ts` (modified: `60_000ms` timeout & wake-up message)
  - `mobile/src/services/apiConfig.ts` (modified: `PRODUCTION_API_URL` pointing to `medfinder-api`)
  - `supabase/config.toml` (untracked: `verify_jwt = false`)
  - `supabase/functions/medfinder-api/{auth.ts,db.ts,errors.ts,index.ts,router.ts,index.test.ts}` (untracked: Edge Function & tests)
  - `.gitignore` (modified: security exclusions)
- **Required Documentation:**
  - `docs/supabase-migration/stage-m1/*.md`, `002_rpc_functions_DRAFT_NOT_EXECUTED.sql`, `003_rls_policies_DRAFT_NOT_EXECUTED.sql`
  - `docs/supabase-migration/stage-m2/M2_STEP_1` through `M2_STEP_9` reports
- **Generated or Temporary (Now Ignored):**
  - `docs/supabase-migration/stage-m1/backups/medfinder_pre_m1_20261221_212015Z.dump`
  - `supabase/.temp/{cli-latest,linked-project.json}`
- **Unrelated:**
  - `lake-tana-simulation/`
- **Needs Owner Decision:**
  - `mvnwDebug`, `mvnwDebug.cmd` (retain or remove)

## 5. `dev` and `main` Comparison (`PASS`)
- **`dev` vs `origin/dev`:** `0` ahead, `0` behind (`7817d23`).
- **`main` vs `origin/main`:** `0` ahead, `9` behind (`ffee162` vs `c77bcc7`). Strictly fast-forward, zero divergence. The 9 commits on `origin/main` are PRs #2 and #3 (`Pharmacy`, `Customer`, `ReservationRepository`, `ReservationService`, `DatabaseConnection`).
- **Safe Fast-Forward Command (does not affect `dev`):** `git fetch origin && git branch -f main origin/main`

## 6. Maven Test Environment Diagnosis (`PARTIAL`)
- **Root Cause:** `DatabaseConnection.getConnection()` reads `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_SSLMODE` from environment variables first, falling back to `.env`.
- **Observed Behavior:** `36` of `42` tests (unit tests in `ApiExecutorTest`, `ApiServerTest`, `PrototypeSeedImporterTest`, `RateLimiterTest`, `TokenServiceTest`) run independently of PostgreSQL and **PASS**. The `6` integration tests (`ApiIntegrationTest`, `AuthControllerTest` x2, `InventoryControllerTest`, `ReservationControllerTest`, `SearchControllerTest`) fell back to `.env` (`DB_HOST` pointing to Supabase) and timed out (`SocketTimeoutException: Connect timed out`).
- **Safety Note & Recommendation:** Never run Maven integration tests against `.env` production credentials. Always override `DB_HOST=127.0.0.1`, `DB_PORT=<local_port>`, `DB_NAME=<disposable_db>`, `DB_USER=postgres`, `DB_SSLMODE=disable` in the shell against a disposable local PostgreSQL 17 instance, or run unit-only tests via `.\mvnw.cmd test "-Dtest=ApiExecutorTest,ApiServerTest,PrototypeSeedImporterTest,RateLimiterTest,TokenServiceTest"`.

## 7. GitHub Team Readiness (`PARTIAL`)
- **Confirmed Collaborators & Assignments:**
  - `Ziyad-Darse` — Integration and architecture (`dev` / `main`)
  - `asiya-ahmed-ibrahim` (`[REDACTED EMAIL]`) — Java backend (`feature/java-backend`)
  - `Duguma-04` (`[REDACTED EMAIL]`) — Supabase and database (`feature/supabase`)
  - `SiyaneTadesseBekele` (`[REDACTED EMAIL]`) — Mobile application (`feature/mobile-app`)
  - `DawitShuma` (`[REDACTED EMAIL]`) — Documentation and deployment (`docs/project-documentation`)
- **Pending Confirmation:**
  - **Sisay Merga** (`[REDACTED EMAIL]`) — Testing and quality assurance (`testing/quality-assurance`): GitHub username unconfirmed; not yet added as collaborator.

## 8. Remaining Risks
1. `lake-tana-simulation/` is still in the workspace root (move outside repo before `git add`).
2. `.\mvnw.cmd test` defaults to `.env` if `DB_*` env vars are not overridden to a disposable local DB.
3. Sisay Merga's GitHub username must be confirmed before creating/assigning `testing/quality-assurance`.

## 9. Exact Recommended Git Operations for Next Stage (Not Executed)
1. Move `lake-tana-simulation/` outside the repository (and decide on `mvnwDebug`/`mvnwDebug.cmd`).
2. Sync local `main`: `git fetch origin && git branch -f main origin/main`
3. Verify `git status` shows zero `.dump`, `.env`, or `.temp` files, then stage & commit M2 changes on `dev` and push to `origin/dev`.
4. Create and push the confirmed contributor branches from `dev`: `feature/java-backend`, `feature/mobile-app`, `feature/supabase`, `docs/project-documentation` (and `testing/quality-assurance` once Sisay Merga's GitHub username is confirmed and he accepts collaborator invite).
