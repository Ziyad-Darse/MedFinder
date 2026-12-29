import React from 'react';
import { Alert, Linking, Pressable, StyleSheet, Text, View } from 'react-native';
import { COLORS } from '../theme/colors';
import { MedicineSearchResultDto } from '../types/api';

interface MedicineResultCardProps {
  item: MedicineSearchResultDto;
  onComparePrices?: (medicineName: string) => void;
  onReserve?: (item: MedicineSearchResultDto) => void;
}

export function MedicineResultCard({
  item,
  onComparePrices,
  onReserve,
}: MedicineResultCardProps) {
  const formattedPrice =
    typeof item.price === 'number' && Number.isFinite(item.price)
      ? `${item.price.toFixed(2)} ETB`
      : 'N/A';

  const hasValidCoordinates =
    typeof item.latitude === 'number' &&
    Number.isFinite(item.latitude) &&
    typeof item.longitude === 'number' &&
    Number.isFinite(item.longitude);

  const hasValidDistance =
    typeof item.distanceKm === 'number' &&
    Number.isFinite(item.distanceKm) &&
    item.distanceKm >= 0;

  const handleOpenDirections = async () => {
    if (!hasValidCoordinates) {
      return;
    }
    const url = `https://www.google.com/maps/dir/?api=1&destination=${item.latitude},${item.longitude}`;
    try {
      const supported = await Linking.canOpenURL(url);
      if (!supported) {
        Alert.alert(
          'Directions Unavailable',
          'Could not open a maps application on this device.'
        );
        return;
      }
      await Linking.openURL(url);
    } catch {
      Alert.alert(
        'Directions Unavailable',
        'Unable to launch Google Maps directions right now.'
      );
    }
  };

  return (
    <View style={styles.card}>
      <View style={styles.topRow}>
        <View style={styles.titleWrap}>
          <Text style={styles.medicineName}>{item.medicineName}</Text>
          <Text style={styles.categoryText}>
            {item.category?.trim() ? item.category : 'Uncategorized'}
            {item.manufacturer?.trim() ? ` • ${item.manufacturer}` : ''}
          </Text>
        </View>
        <View
          style={[
            styles.statusBadge,
            item.available ? styles.inStockBadge : styles.outStockBadge,
          ]}
        >
          <Text
            style={[
              styles.statusText,
              item.available ? styles.inStockText : styles.outStockText,
            ]}
          >
            {item.available
              ? item.isEstimated
                ? `Estimated stock (${item.availableQuantity})`
                : `In Stock (${item.availableQuantity})`
              : 'Out of Stock'}
          </Text>
        </View>
      </View>

      {item.isEstimated || item.isPrototype ? (
        <View
          style={styles.estimateBanner}
          accessibilityLabel="Prototype estimate notice: indicative price and stock, not verified live pharmacy inventory"
        >
          <Text style={styles.estimateText}>
            {item.isEstimated
              ? 'Estimated price & estimated stock (prototype data)'
              : 'Prototype pharmacy listing'}
          </Text>
          <Text style={styles.estimateSubtext}>
            Indicative prototype values only — verify actual price and stock directly with the pharmacy.
          </Text>
        </View>
      ) : null}

      <View style={styles.divider} />

      <View style={styles.pharmacyRow}>
        <View style={styles.pharmacyInfo}>
          <Text style={styles.pharmacyName}>{item.pharmacyName}</Text>
          <Text style={styles.pharmacyMeta}>
            {item.pharmacyAddress?.trim()
              ? item.pharmacyAddress
              : 'Address unavailable'}
          </Text>
          {item.pharmacyPhone?.trim() ? (
            <Text style={styles.pharmacyMeta}>{item.pharmacyPhone}</Text>
          ) : null}
          {hasValidDistance ? (
            <Text style={styles.distanceText}>
              {item.distanceKm! < 0.1
                ? 'Less than 0.1 km away'
                : `${item.distanceKm!.toFixed(1)} km away`}
            </Text>
          ) : null}
        </View>
        <View style={styles.priceWrap}>
          <Text style={styles.priceLabel}>
            {item.isEstimated ? 'Estimated price' : 'Price'}
          </Text>
          <Text style={styles.priceValue}>{formattedPrice}</Text>
        </View>
      </View>

      {onComparePrices ||
      (onReserve && item.available && item.availableQuantity > 0) ||
      hasValidCoordinates ? (
        <View style={styles.actionsWrap}>
          {onComparePrices ||
          (onReserve && item.available && item.availableQuantity > 0) ? (
            <View style={styles.actionsRow}>
              {onComparePrices ? (
                <Pressable
                  onPress={() => onComparePrices(item.medicineName)}
                  style={({ pressed }) => [
                    styles.compareButton,
                    pressed && styles.compareButtonPressed,
                  ]}
                >
                  <Text style={styles.compareButtonText}>Compare Prices</Text>
                </Pressable>
              ) : null}
              {onReserve && item.available && item.availableQuantity > 0 ? (
                item.isPrototype ? (
                  <View
                    style={styles.prototypeReserveDisabled}
                    accessibilityRole="button"
                    accessibilityState={{ disabled: true }}
                    accessibilityLabel="Reservation unavailable for prototype pharmacy listing"
                  >
                    <Text style={styles.prototypeReserveDisabledText}>
                      View Only (Prototype)
                    </Text>
                  </View>
                ) : (
                  <Pressable
                    onPress={() => onReserve(item)}
                    style={({ pressed }) => [
                      styles.reserveButton,
                      pressed && styles.compareButtonPressed,
                    ]}
                  >
                    <Text style={styles.reserveButtonText}>Reserve</Text>
                  </Pressable>
                )
              ) : null}
            </View>
          ) : null}

          {hasValidCoordinates ? (
            <Pressable
              onPress={() => {
                void handleOpenDirections();
              }}
              style={({ pressed }) => [
                styles.directionsButton,
                pressed && styles.compareButtonPressed,
              ]}
              accessibilityRole="button"
              accessibilityLabel={`Get directions to ${item.pharmacyName}`}
            >
              <Text style={styles.directionsButtonText}>Get Directions</Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 12,
    padding: 16,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    marginBottom: 12,
  },
  topRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: 10,
  },
  titleWrap: {
    flex: 1,
  },
  medicineName: {
    fontSize: 17,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 3,
  },
  categoryText: {
    fontSize: 13,
    color: COLORS.textMuted,
  },
  statusBadge: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
  },
  inStockBadge: {
    backgroundColor: '#DCFCE7',
  },
  outStockBadge: {
    backgroundColor: '#F1F5F9',
  },
  statusText: {
    fontSize: 12,
    fontWeight: '700',
  },
  inStockText: {
    color: '#166534',
  },
  outStockText: {
    color: '#64748B',
  },
  divider: {
    height: 1,
    backgroundColor: COLORS.borderSubtle,
    marginVertical: 12,
  },
  pharmacyRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: 12,
  },
  pharmacyInfo: {
    flex: 1,
    gap: 2,
  },
  pharmacyName: {
    fontSize: 15,
    fontWeight: '600',
    color: COLORS.text,
  },
  pharmacyMeta: {
    fontSize: 13,
    color: COLORS.textMuted,
  },
  priceWrap: {
    alignItems: 'flex-end',
  },
  priceLabel: {
    fontSize: 11,
    color: COLORS.textMuted,
    textTransform: 'uppercase',
    fontWeight: '600',
  },
  priceValue: {
    fontSize: 18,
    fontWeight: '700',
    color: COLORS.primary,
  },
  estimateBanner: {
    marginTop: 10,
    backgroundColor: '#FEF3C7',
    borderWidth: 1,
    borderColor: '#FDE68A',
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  estimateText: {
    fontSize: 12,
    fontWeight: '600',
    color: '#92400E',
  },
  estimateSubtext: {
    marginTop: 2,
    fontSize: 11,
    lineHeight: 15,
    color: '#78350F',
  },
  distanceText: {
    marginTop: 2,
    fontSize: 13,
    fontWeight: '700',
    color: COLORS.primary,
  },
  actionsWrap: {
    marginTop: 12,
    gap: 8,
  },
  actionsRow: {
    flexDirection: 'row',
    gap: 10,
  },
  directionsButton: {
    backgroundColor: '#EFF6FF',
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 8,
    paddingVertical: 10,
    alignItems: 'center',
  },
  directionsButtonText: {
    color: COLORS.primaryDark,
    fontSize: 13,
    fontWeight: '700',
  },
  compareButton: {
    flex: 1,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 8,
    paddingVertical: 10,
    alignItems: 'center',
  },
  reserveButton: {
    flex: 1,
    backgroundColor: COLORS.primary,
    borderRadius: 8,
    paddingVertical: 10,
    alignItems: 'center',
  },
  compareButtonPressed: {
    opacity: 0.8,
  },
  compareButtonText: {
    color: COLORS.primary,
    fontSize: 13,
    fontWeight: '700',
  },
  reserveButtonText: {
    color: COLORS.white,
    fontSize: 13,
    fontWeight: '700',
  },
  prototypeReserveDisabled: {
    flex: 1,
    backgroundColor: '#F1F5F9',
    borderWidth: 1,
    borderColor: '#CBD5E1',
    borderRadius: 8,
    paddingVertical: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  prototypeReserveDisabledText: {
    color: '#64748B',
    fontSize: 12,
    fontWeight: '600',
  },
});
