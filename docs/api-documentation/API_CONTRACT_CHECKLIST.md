# MedFinder API Contract Verification Checklist

Verified directly against `ApiServer.java`, `HttpHelper.java`, `AuthController.java`, `SearchController.java`, `ReservationController.java`, `TokenService.java`, `com.medfinder.dto.*`, and `src/test/java/com/medfinder/test/*`.

---

## 1. Endpoint Contract Verification

| # | Method & Path | Auth / Role | Request / Query / Path | Response & Status Codes | Verified By | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | `GET /api/health` | Public | None | `200` (`status`, `service`, `timestamp`), `204` (`OPTIONS`), `405` | `ApiServer.handleHealth`, `ApiServerTest` | **PASS** |
| 2 | `POST /api/auth/register/customer` | Public | `CustomerRegisterRequest` (`username`, `email`, `password`, `phoneNumber`, `address`) | `201` (`AuthResponse`), `400`, `405`, `409`, `413`, `500` | `AuthController`, `AuthControllerTest` | **PASS** |
| 3 | `POST /api/auth/register/pharmacy` | Public | `PharmacyRegisterRequest` (`username`, `loginEmail`, `password`, `pharmacyName`, `address`, `phoneNumber`, `contactEmail`, `openingHours`) | `201` (`AuthResponse`), `400`, `405`, `409`, `413`, `500` | `AuthController`, `AuthControllerTest` | **PASS** |
| 4 | `POST /api/auth/login` | Public | `LoginRequest` (`usernameOrEmail`, `password`) | `200` (`AuthResponse`), `400`, `401`, `405`, `413`, `500` | `AuthController`, `AuthControllerTest` | **PASS** |
| 5 | `GET /api/medicines/search` | Public | Query: `name` (required) | `200` (`List<MedicineSearchResultDto>`), `400`, `405`, `500` | `SearchController`, `SearchControllerTest` | **PASS** |
| 6 | `GET /api/medicines/category` | Public | Query: `category` (required) | `200` (`List<MedicineSearchResultDto>`), `400`, `405`, `500` | `SearchController`, `SearchControllerTest` | **PASS** |
| 7 | `GET /api/medicines/available` | Public | Query: `name` (required) | `200` (`List<MedicineSearchResultDto>`), `400`, `405`, `500` | `SearchController`, `SearchControllerTest` | **PASS** |
| 8 | `GET /api/medicines/compare` | Public | Query: `name` (required) | `200` (`List<MedicineSearchResultDto>`), `400`, `405`, `500` | `SearchController`, `SearchControllerTest` | **PASS** |
| 9 | `GET /api/medicines/nearby` | Public | Query: `name` + (`lat`, `lon`, optional `radiusKm > 0`) or `address` fallback | `200` (`List<MedicineSearchResultDto>`), `400` (invalid `lat`/`lon`/`radiusKm` or missing params), `405`, `500` | `SearchController`, `SearchControllerTest` | **PASS** |
| 10 | `POST /api/reservations` | Bearer (`CUSTOMER`) | `CreateReservationRequest` (`pharmacyId`, `items: [{medicineId, quantity}]`) | `201` (`ReservationResponse`), `400`, `401`, `403`, `404`, `405`, `413`, `500` | `ReservationController`, `ReservationControllerTest` | **PASS** |
| 11 | `GET /api/reservations/customer` | Bearer (`CUSTOMER`) | None | `200` (`List<ReservationResponse>`), `401`, `403`, `405`, `500` | `ReservationController`, `ReservationControllerTest` | **PASS** |
| 12 | `GET /api/reservations/pharmacy` | Bearer (`PHARMACY`) | Optional query: `status` | `200` (`List<ReservationResponse>`), `400`, `401`, `403`, `405`, `500` | `ReservationController`, `ReservationControllerTest` | **PASS** |
| 13 | `GET /api/reservations/{id}` | Bearer (`CUSTOMER` or `PHARMACY`, owner) | Path: `id` | `200` (`ReservationResponse`), `400`, `401`, `403`, `404`, `405`, `500` | `ReservationController`, `ReservationControllerTest` | **PASS** |
| 14 | `PATCH /api/reservations/{id}/approve` | Bearer (`PHARMACY`, owner) | Path: `id` | `200` (`ReservationResponse`), `400`, `401`, `403`, `404`, `405`, `409`, `500` | `ReservationController`, `ReservationControllerTest` | **PASS** |
| 15 | `PATCH /api/reservations/{id}/reject` | Bearer (`PHARMACY`, owner) | Path: `id` | `200` (`ReservationResponse`), `400`, `401`, `403`, `404`, `405`, `409`, `500` | `ReservationController`, `ReservationControllerTest` | **PASS** |
| 16 | `PATCH /api/reservations/{id}/cancel` | Bearer (`CUSTOMER`, owner) | Path: `id` | `200` (`ReservationResponse`), `400`, `401`, `403`, `404`, `405`, `409`, `500` | `ReservationController`, `ReservationControllerTest` | **PASS** |
| 17 | Unknown routes (`/api/...`) | Public | Any | `404` (`ErrorResponse`), `204` (`OPTIONS`) | `ApiServer.handleNotFound`, `ApiServerTest` | **PASS** |
| 18 | `GET /api/medicines/catalog` | Public | Query: `name` (required) | `200` (`List<MedicineDto>`), `400`, `405`, `500` | `InventoryController`, `InventoryControllerTest` | **PASS** |
| 19 | `POST /api/medicines/catalog` | Bearer (`PHARMACY`) | `CreateMedicineRequest` | `201` (`MedicineDto`), `400`, `401`, `403`, `405`, `413`, `500` | `InventoryController`, `InventoryControllerTest` | **PASS** |
| 20 | `GET /api/pharmacy/inventory` | Bearer (`PHARMACY`) | None | `200` (`List<InventoryItemDto>`), `401`, `403`, `405`, `500` | `InventoryController`, `InventoryControllerTest` | **PASS** |
| 21 | `POST /api/pharmacy/inventory` | Bearer (`PHARMACY`) | `AddInventoryRequest` (`medicineId`, `price`, `quantityAvailable`) | `201` (`InventoryItemDto`), `400`, `401`, `403`, `404`, `405`, `409`, `413`, `500` | `InventoryController`, `InventoryControllerTest` | **PASS** |
| 22 | `PATCH /api/pharmacy/inventory/{medicineId}/price` | Bearer (`PHARMACY`, owner) | Path: `medicineId`, `UpdatePriceRequest` | `200` (`InventoryItemDto`), `400`, `401`, `403`, `404`, `405`, `413`, `500` | `InventoryController`, `InventoryControllerTest` | **PASS** |
| 23 | `PATCH /api/pharmacy/inventory/{medicineId}/stock` | Bearer (`PHARMACY`, owner) | Path: `medicineId`, `UpdateStockRequest` | `200` (`InventoryItemDto`), `400`, `401`, `403`, `404`, `405`, `413`, `500` | `InventoryController`, `InventoryControllerTest` | **PASS** |
| 24 | `DELETE /api/pharmacy/inventory/{medicineId}` | Bearer (`PHARMACY`, owner) | Path: `medicineId` | `200` (`deleted`, `pharmacyId`, `medicineId`), `400`, `401`, `403`, `404`, `405`, `500` | `InventoryController`, `InventoryControllerTest` | **PASS** |

---

## 2. Cross-Cutting Contract Checks

- **JSON field names & types match DTOs:** **PASS** (`UserDto`, `AuthResponse`, `ErrorResponse`, `MedicineSearchResultDto` including `latitude`, `longitude`, `distanceKm`, `isPrototype`, `isEstimated`, `CreateReservationRequest`, `ReservationItemRequest`, `ReservationResponse`, `ReservationItemResponse`).
- **Error response structure (`status`, `error`, `message`, `timestamp`):** **PASS** (`ErrorResponse` via `HttpHelper.handleException`).
- **Reservation ownership & anti-impersonation:** **PASS** (`CreateReservationRequest` has no `customerId`; `ReservationController` derives `customerId` from `auth.getUserId()` and `pharmacyId` from `pharmacyRepository.findByOwnerUserId(auth.getUserId())`).
- **No secrets, passwords, hashes, or real credentials in docs:** **PASS** (all examples use fictional placeholders).
- **CORS & HTTP security headers:** **PASS** (`Access-Control-Allow-Methods: GET, POST, PATCH, DELETE, OPTIONS`, `Access-Control-Allow-Headers: Content-Type, Authorization`, configurable `API_ALLOWED_ORIGINS`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control: no-store`, `Content-Type: application/json; charset=UTF-8`).
## 3. Error Handling & Edge-Case Checks
- Standardized error responses: PASS (invalid inputs, unauthorized access, and missing resources return consistent HTTP status codes 400, 401, 403, and 404 with clear JSON error messages).
- Pagination & empty result handling: PASS (list and search endpoints return an empty array [] with HTTP 200 rather than errors when no matching medicines or pharmacies are found).
- Input boundary validation: PASS (query parameters and request bodies reject empty strings, negative quantities, and out-of-range coordinates before reaching the database layer).