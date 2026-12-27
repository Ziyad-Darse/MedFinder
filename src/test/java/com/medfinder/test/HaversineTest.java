package com.medfinder.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.medfinder.repository.InventoryRepository;
import org.junit.jupiter.api.Test;

class HaversineTest {

    @Test
    void identicalCoordinatesReturnZeroDistance() {
        assertEquals(0.0, InventoryRepository.calculateHaversineDistanceKm(9.03, 38.74, 9.03, 38.74), 1e-9);
    }

    @Test
    void distanceIsSymmetricAndMatchesKnownAddisAbabaSeparation() {
        // Meskel Square (9.0108, 38.7613) -> Bole Airport (8.9779, 38.7993)
        double forward = InventoryRepository.calculateHaversineDistanceKm(9.0108, 38.7613, 8.9779, 38.7993);
        double reverse = InventoryRepository.calculateHaversineDistanceKm(8.9779, 38.7993, 9.0108, 38.7613);

        assertEquals(forward, reverse, 1e-9);
        double rounded = Math.round(forward * 1000.0) / 1000.0;
        assertTrue(rounded > 5.0 && rounded < 6.0, "Expected ~5.5 km between Meskel Square and Bole Airport, got " + rounded);
    }

    @Test
    void matchesReferenceThreeDecimalParityCoordinates() {
        // Matches mobile/src/utils/nearbySearch.test.ts Java parity reference points
        double d1 = Math.round(InventoryRepository.calculateHaversineDistanceKm(9.0192, 38.7525, 8.9806, 38.7578) * 1000.0) / 1000.0;
        double d2 = Math.round(InventoryRepository.calculateHaversineDistanceKm(9.0192, 38.7525, 9.0108, 38.7613) * 1000.0) / 1000.0;

        assertEquals(4.331, d1, 0.001);
        assertEquals(1.344, d2, 0.001);
    }
}
