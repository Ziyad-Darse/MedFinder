import assert from 'node:assert/strict';
import test from 'node:test';
import type { MedicineSearchResultDto } from '../types/api.ts';
import {
  calculateHaversineDistanceKm,
  filterAndRankNearbyCategoryResults,
  filterCategoryResults,
  isValidCoordinate,
  resolveNearbySearchTarget,
} from './nearbySearch.ts';

function makeResult(
  overrides: Partial<MedicineSearchResultDto>
): MedicineSearchResultDto {
  return {
    medicineId: 1,
    medicineName: 'Paracetamol 500 mg',
    description: 'Pain reliever',
    category: 'Painkiller',
    manufacturer: 'EFDA Registered',
    pharmacyId: 100,
    pharmacyName: 'Alpha Pharmacy',
    pharmacyAddress: 'Addis Ababa',
    pharmacyPhone: '+251111000000',
    price: 100,
    availableQuantity: 10,
    available: true,
    latitude: 9.0192,
    longitude: 38.7525,
    distanceKm: null,
    isPrototype: true,
    isEstimated: true,
    ...overrides,
  };
}

test('calculateHaversineDistanceKm matches zero and known Addis Ababa distances', () => {
  assert.equal(
    calculateHaversineDistanceKm(9.0192, 38.7525, 9.0192, 38.7525),
    0
  );

  // ~0.1 deg north is ~11.119 km
  const distNorth = calculateHaversineDistanceKm(9.0, 38.75, 9.1, 38.75);
  assert.ok(distNorth > 11.1 && distNorth < 11.15, `Unexpected distance: ${distNorth}`);

  // Exact rounding to 3 decimals
  assert.equal(
    distNorth,
    Math.round(distNorth * 1000) / 1000
  );
});

test('isValidCoordinate accepts valid WGS84 coordinates and rejects invalid values', () => {
  assert.equal(isValidCoordinate(9.0192, 38.7525), true);
  assert.equal(isValidCoordinate(-90, -180), true);
  assert.equal(isValidCoordinate(90, 180), true);

  assert.equal(isValidCoordinate(null, 38.75), false);
  assert.equal(isValidCoordinate(9.0, undefined), false);
  assert.equal(isValidCoordinate(NaN, 38.75), false);
  assert.equal(isValidCoordinate(9.0, Infinity), false);
  assert.equal(isValidCoordinate(91, 38.75), false);
  assert.equal(isValidCoordinate(-91, 38.75), false);
  assert.equal(isValidCoordinate(9.0, 181), false);
  assert.equal(isValidCoordinate(9.0, -181), false);
  assert.equal(isValidCoordinate('9.0', 38.75), false);
});

test('filterAndRankNearbyCategoryResults filters stock, coordinates, radius, and sorts nearest-then-price-then-name', () => {
  const userLat = 9.0;
  const userLon = 38.75;

  const items: MedicineSearchResultDto[] = [
    // Farther in-stock (~11.12 km) — excluded at 10 km, included at 25 km
    makeResult({
      pharmacyId: 1,
      pharmacyName: 'Far Pharmacy',
      latitude: 9.1,
      longitude: 38.75,
      price: 50,
    }),
    // Near (~2.22 km), higher price
    makeResult({
      pharmacyId: 2,
      pharmacyName: 'Beta Pharmacy',
      latitude: 9.02,
      longitude: 38.75,
      price: 120,
    }),
    // Exact same distance (~2.22 km), lower price -> ranks before Beta
    makeResult({
      pharmacyId: 3,
      pharmacyName: 'Gamma Pharmacy',
      latitude: 9.02,
      longitude: 38.75,
      price: 90,
    }),
    // Exact same distance & price as Gamma, alphabetically earlier -> ranks first
    makeResult({
      pharmacyId: 4,
      pharmacyName: 'Alpha Pharmacy',
      latitude: 9.02,
      longitude: 38.75,
      price: 90,
    }),
    // Out of stock (quantity 0) -> excluded
    makeResult({
      pharmacyId: 5,
      pharmacyName: 'Empty Pharmacy',
      latitude: 9.001,
      longitude: 38.75,
      available: false,
      availableQuantity: 0,
    }),
    // Out of stock (flag false even with positive qty) -> excluded
    makeResult({
      pharmacyId: 6,
      pharmacyName: 'Unavailable Pharmacy',
      latitude: 9.001,
      longitude: 38.75,
      available: false,
      availableQuantity: 5,
    }),
    // Missing coordinates -> excluded & counted
    makeResult({
      pharmacyId: 7,
      pharmacyName: 'NoCoords Pharmacy',
      latitude: null,
      longitude: null,
    }),
    // Out-of-range coordinates -> excluded & counted
    makeResult({
      pharmacyId: 8,
      pharmacyName: 'BadCoords Pharmacy',
      latitude: 120,
      longitude: 38.75,
    }),
  ];

  const within10 = filterAndRankNearbyCategoryResults(
    items,
    userLat,
    userLon,
    10
  );
  assert.equal(within10.skippedMissingCoordinates, 2);
  assert.deepEqual(
    within10.results.map((r) => r.pharmacyName),
    ['Alpha Pharmacy', 'Gamma Pharmacy', 'Beta Pharmacy']
  );
  assert.ok(within10.results.every((r) => typeof r.distanceKm === 'number' && r.distanceKm <= 10));

  const within25 = filterAndRankNearbyCategoryResults(
    items,
    userLat,
    userLon,
    25
  );
  assert.equal(within25.results.length, 4);
  assert.equal(within25.results[3].pharmacyName, 'Far Pharmacy');
});

test('filterAndRankNearbyCategoryResults returns empty for invalid user coordinates', () => {
  const res = filterAndRankNearbyCategoryResults(
    [makeResult({})],
    NaN,
    38.75,
    10
  );
  assert.deepEqual(res, { results: [], skippedMissingCoordinates: 0 });
});

test('filterCategoryResults filters out-of-stock items only when inStockOnly is true', () => {
  const items = [
    makeResult({ pharmacyId: 1, available: true, availableQuantity: 5 }),
    makeResult({ pharmacyId: 2, available: false, availableQuantity: 0 }),
    makeResult({ pharmacyId: 3, available: true, availableQuantity: 0 }),
  ];

  assert.equal(filterCategoryResults(items, false).length, 3);
  const filtered = filterCategoryResults(items, true);
  assert.deepEqual(
    filtered.map((i) => i.pharmacyId),
    [1]
  );
});

test('resolveNearbySearchTarget preserves medicine-name precedence and handles category fallback', () => {
  // Existing medicine-name nearby search regression
  assert.deepEqual(resolveNearbySearchTarget('  Amoxicillin  ', null), {
    kind: 'name',
    query: 'Amoxicillin',
  });
  // Medicine name wins even if a category was previously active
  assert.deepEqual(resolveNearbySearchTarget('Ibuprofen', 'Painkiller'), {
    kind: 'name',
    query: 'Ibuprofen',
  });
  // Category-based nearby search when name input is blank
  assert.deepEqual(resolveNearbySearchTarget('   ', 'Painkiller'), {
    kind: 'category',
    category: 'Painkiller',
  });
  // Missing both -> validation error
  assert.deepEqual(resolveNearbySearchTarget('', null), { kind: 'missing' });
  assert.deepEqual(resolveNearbySearchTarget('  ', '  '), { kind: 'missing' });
});

test('filterAndRankNearbyCategoryResults keeps two distinct medicines from the same pharmacy sorted by price', () => {
  const userLat = 9.0192;
  const userLon = 38.7525;
  const items: MedicineSearchResultDto[] = [
    makeResult({
      pharmacyId: 42,
      pharmacyName: 'Kenuma Pharmacy',
      medicineId: 10,
      medicineName: 'Paracetamol 500 mg',
      price: 120,
      latitude: 9.0108,
      longitude: 38.7613,
      available: true,
      availableQuantity: 15,
    }),
    makeResult({
      pharmacyId: 42,
      pharmacyName: 'Kenuma Pharmacy',
      medicineId: 11,
      medicineName: 'Ibuprofen 400 mg',
      price: 90,
      latitude: 9.0108,
      longitude: 38.7613,
      available: true,
      availableQuantity: 8,
    }),
  ];

  const { results, skippedMissingCoordinates } =
    filterAndRankNearbyCategoryResults(items, userLat, userLon, 5);
  assert.equal(skippedMissingCoordinates, 0);
  assert.equal(results.length, 2);
  assert.deepEqual(
    results.map((r) => `${r.pharmacyId}:${r.medicineId}:${r.medicineName}`),
    ['42:11:Ibuprofen 400 mg', '42:10:Paracetamol 500 mg']
  );
  assert.equal(results[0].distanceKm, 1.344);
  assert.equal(results[1].distanceKm, 1.344);
});

test('calculateHaversineDistanceKm matches Java InventoryRepository formula to 3 decimals', () => {
  // Expected values independently computed with Java Math.toRadians / Math.atan2 / Math.round
  assert.equal(
    calculateHaversineDistanceKm(9.0192, 38.7525, 8.9806, 38.7578),
    4.331
  );
  assert.equal(
    calculateHaversineDistanceKm(9.0192, 38.7525, 9.0108, 38.7613),
    1.344
  );
});

test('filterAndRankNearbyCategoryResults handles empty list and all out-of-stock items', () => {
  assert.deepEqual(
    filterAndRankNearbyCategoryResults([], 9.0192, 38.7525, 10),
    { results: [], skippedMissingCoordinates: 0 }
  );

  const allOutOfStock: MedicineSearchResultDto[] = [
    makeResult({
      pharmacyId: 1,
      available: false,
      availableQuantity: 0,
      latitude: 9.02,
      longitude: 38.753,
    }),
    makeResult({
      pharmacyId: 2,
      available: true,
      availableQuantity: 0,
      latitude: 9.02,
      longitude: 38.753,
    }),
  ];
  assert.deepEqual(
    filterAndRankNearbyCategoryResults(allOutOfStock, 9.0192, 38.7525, 10),
    { results: [], skippedMissingCoordinates: 0 }
  );
});

test('filterAndRankNearbyCategoryResults respects exact radius boundary', () => {
  const userLat = 9.0192;
  const userLon = 38.7525;
  const targetLat = 9.0108;
  const targetLon = 38.7613;
  const exactDistance = calculateHaversineDistanceKm(
    userLat,
    userLon,
    targetLat,
    targetLon
  );
  assert.equal(exactDistance, 1.344);

  const item = makeResult({
    pharmacyId: 90,
    pharmacyName: 'Boundary Pharmacy',
    latitude: targetLat,
    longitude: targetLon,
  });

  // Included when radius equals distance exactly
  const atBoundary = filterAndRankNearbyCategoryResults(
    [item],
    userLat,
    userLon,
    exactDistance
  );
  assert.equal(atBoundary.results.length, 1);

  // Excluded just inside the boundary
  const justInside = filterAndRankNearbyCategoryResults(
    [item],
    userLat,
    userLon,
    exactDistance - 0.001
  );
  assert.equal(justInside.results.length, 0);
});

test('filterAndRankNearbyCategoryResults breaks equal-distance ties by price ascending', () => {
  const userLat = 9.0192;
  const userLon = 38.7525;
  const lat = 9.025;
  const lon = 38.758;
  const items: MedicineSearchResultDto[] = [
    makeResult({
      pharmacyId: 10,
      pharmacyName: 'Zed Pharmacy',
      latitude: lat,
      longitude: lon,
      price: 250,
    }),
    makeResult({
      pharmacyId: 11,
      pharmacyName: 'Mid Pharmacy',
      latitude: lat,
      longitude: lon,
      price: 120.5,
    }),
    makeResult({
      pharmacyId: 12,
      pharmacyName: 'Budget Pharmacy',
      latitude: lat,
      longitude: lon,
      price: 89.99,
    }),
  ];

  const { results } = filterAndRankNearbyCategoryResults(
    items,
    userLat,
    userLon,
    10
  );
  assert.deepEqual(
    results.map((r) => r.price),
    [89.99, 120.5, 250]
  );
});
