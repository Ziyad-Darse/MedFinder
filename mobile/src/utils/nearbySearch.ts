import type { MedicineSearchResultDto } from '../types/api';

const EARTH_RADIUS_KM = 6371.0;

function toRadians(degrees: number): number {
  return (degrees * Math.PI) / 180;
}

/**
 * Validates that latitude and longitude are finite numbers within WGS84 bounds.
 */
export function isValidCoordinate(lat: unknown, lon: unknown): boolean {
  return (
    typeof lat === 'number' &&
    typeof lon === 'number' &&
    Number.isFinite(lat) &&
    Number.isFinite(lon) &&
    lat >= -90 &&
    lat <= 90 &&
    lon >= -180 &&
    lon <= 180
  );
}

/**
 * Computes great-circle distance in km using the same Haversine formula
 * and 3-decimal rounding as InventoryRepository.calculateHaversineDistanceKm.
 */
export function calculateHaversineDistanceKm(
  lat1: number,
  lon1: number,
  lat2: number,
  lon2: number
): number {
  const dLat = toRadians(lat2 - lat1);
  const dLon = toRadians(lon2 - lon1);
  const a =
    Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0) +
    Math.cos(toRadians(lat1)) *
      Math.cos(toRadians(lat2)) *
      Math.sin(dLon / 2.0) *
      Math.sin(dLon / 2.0);
  const c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
  const distKm = EARTH_RADIUS_KM * c;
  return Math.round(distKm * 1000.0) / 1000.0;
}

export function isMedicineInStock(item: MedicineSearchResultDto): boolean {
  return item.available === true && item.availableQuantity > 0;
}

export function filterCategoryResults(
  items: MedicineSearchResultDto[],
  inStockOnly: boolean
): MedicineSearchResultDto[] {
  if (!inStockOnly) {
    return items;
  }
  return items.filter(isMedicineInStock);
}

export interface NearbyCategoryFilterResult {
  results: MedicineSearchResultDto[];
  skippedMissingCoordinates: number;
}

/**
 * Filters category results to in-stock items with valid pharmacy coordinates
 * within `radiusKm`, annotates `distanceKm`, and ranks nearest first
 * (tie-breaking by price ascending, then pharmacyName case-insensitively).
 */
export function filterAndRankNearbyCategoryResults(
  items: MedicineSearchResultDto[],
  userLat: number,
  userLon: number,
  radiusKm: number
): NearbyCategoryFilterResult {
  if (!isValidCoordinate(userLat, userLon)) {
    return { results: [], skippedMissingCoordinates: 0 };
  }

  let skippedMissingCoordinates = 0;
  const nearby: MedicineSearchResultDto[] = [];

  for (const item of items) {
    if (!isMedicineInStock(item)) {
      continue;
    }
    const lat = item.latitude;
    const lon = item.longitude;
    if (
      !isValidCoordinate(lat, lon) ||
      typeof lat !== 'number' ||
      typeof lon !== 'number'
    ) {
      skippedMissingCoordinates += 1;
      continue;
    }
    const distanceKm = calculateHaversineDistanceKm(userLat, userLon, lat, lon);
    if (radiusKm > 0 && distanceKm > radiusKm) {
      continue;
    }
    nearby.push({
      ...item,
      distanceKm,
    });
  }

  nearby.sort((a, b) => {
    const aDist = a.distanceKm ?? Number.MAX_VALUE;
    const bDist = b.distanceKm ?? Number.MAX_VALUE;
    if (aDist !== bDist) {
      return aDist - bDist;
    }
    if (a.price !== b.price) {
      return a.price - b.price;
    }
    return a.pharmacyName.localeCompare(b.pharmacyName, undefined, {
      sensitivity: 'base',
    });
  });

  return { results: nearby, skippedMissingCoordinates };
}

export type NearbySearchMode =
  | { kind: 'name'; query: string }
  | { kind: 'category'; category: string }
  | { kind: 'missing' };

/**
 * Resolves whether Find Nearby Pharmacies should run a name-based nearby search,
 * a category-based nearby search, or report missing input.
 * Medicine name always takes precedence when entered so existing behavior is preserved.
 */
export function resolveNearbySearchTarget(
  query: string,
  activeCategory: string | null
): NearbySearchMode {
  const trimmedQuery = query.trim();
  if (trimmedQuery.length > 0) {
    return { kind: 'name', query: trimmedQuery };
  }
  const trimmedCategory = activeCategory?.trim() ?? '';
  if (trimmedCategory.length > 0) {
    return { kind: 'category', category: trimmedCategory };
  }
  return { kind: 'missing' };
}
