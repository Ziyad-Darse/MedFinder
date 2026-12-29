import React, { useCallback, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useFocusEffect } from '@react-navigation/native';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { ErrorBanner } from '../../components/ErrorBanner';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { pharmacyReservationService } from '../../services/pharmacyReservationService';
import { COLORS } from '../../theme/colors';
import { ReservationResponse, ReservationStatus } from '../../types/api';
import { PharmacyStackParamList } from '../../types/navigation';
import {
  formatCustomerLabel,
  formatEtb,
  formatMedicineLabel,
} from '../../utils/formatting';

type Props = NativeStackScreenProps<
  PharmacyStackParamList,
  'PharmacyReservations'
>;

type FilterOption = 'ALL' | ReservationStatus;

const FILTERS: { key: FilterOption; label: string }[] = [
  { key: 'ALL', label: 'All' },
  { key: 'PENDING', label: 'Pending' },
  { key: 'APPROVED', label: 'Approved' },
  { key: 'REJECTED', label: 'Rejected' },
  { key: 'CANCELLED', label: 'Cancelled' },
];

const STATUS_STYLES: Record<ReservationStatus, { bg: string; text: string }> =
  {
    PENDING: { bg: '#FEF3C7', text: '#92400E' },
    APPROVED: { bg: '#DCFCE7', text: '#166534' },
    REJECTED: { bg: '#FEE2E2', text: '#991B1B' },
    CANCELLED: { bg: '#F1F5F9', text: '#475569' },
  };

export function PharmacyReservationsScreen({ navigation, route }: Props) {
  const { token, signOut } = useAuth();
  const [selectedFilter, setSelectedFilter] = useState<FilterOption>(
    route.params?.initialStatus ?? 'ALL'
  );
  const [reservations, setReservations] = useState<ReservationResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const loadReservations = useCallback(
    async (filter: FilterOption, refresh = false) => {
      if (!token) {
        setErrorMessage('Your session has expired. Please sign in again.');
        setIsLoading(false);
        return;
      }

      if (refresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setErrorMessage(null);

      try {
        const statusParam = filter === 'ALL' ? undefined : filter;
        const data = await pharmacyReservationService.listReservations(
          token,
          statusParam
        );
        setReservations(data);
      } catch (error) {
        if (error instanceof ApiClientError && error.status === 401) {
          setErrorMessage('Your session has expired. Please sign in again.');
          void signOut();
        } else {
          setErrorMessage(
            error instanceof Error
              ? error.message
              : 'Unable to load pharmacy reservations.'
          );
        }
      } finally {
        setIsLoading(false);
        setIsRefreshing(false);
      }
    },
    [token, signOut]
  );

  useFocusEffect(
    useCallback(() => {
      void loadReservations(selectedFilter, false);
    }, [loadReservations, selectedFilter])
  );

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <View style={styles.filterBarWrap}>
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator
          persistentScrollbar
          contentContainerStyle={styles.filterBar}
          accessibilityRole="tablist"
          accessibilityLabel="Reservation status filters"
        >
          {FILTERS.map((f) => {
            const active = selectedFilter === f.key;
            return (
              <Pressable
                key={f.key}
                onPress={() => setSelectedFilter(f.key)}
                accessibilityRole="tab"
                accessibilityLabel={`${f.label} reservations filter`}
                accessibilityState={{ selected: active }}
                style={[styles.filterChip, active && styles.filterChipActive]}
              >
                <Text
                  style={[
                    styles.filterText,
                    active && styles.filterTextActive,
                  ]}
                >
                  {f.label}
                </Text>
              </Pressable>
            );
          })}
        </ScrollView>
      </View>

      <View style={styles.container}>
        <ErrorBanner message={errorMessage} />

        {isLoading ? (
          <View style={styles.centerState}>
            <ActivityIndicator size="large" color={COLORS.primary} />
            <Text style={styles.stateText}>Loading reservations...</Text>
          </View>
        ) : (
          <FlatList
            data={reservations}
            keyExtractor={(item) => String(item.reservationId)}
            refreshControl={
              <RefreshControl
                refreshing={isRefreshing}
                onRefresh={() => {
                  void loadReservations(selectedFilter, true);
                }}
                colors={[COLORS.primary]}
              />
            }
            contentContainerStyle={styles.listContent}
            renderItem={({ item }) => {
              const badge = STATUS_STYLES[item.status] ?? STATUS_STYLES.PENDING;
              const orderTotal = item.items.reduce(
                (sum, line) => sum + (line.totalPrice ?? 0),
                0
              );
              return (
                <Pressable
                  onPress={() =>
                    navigation.navigate('PharmacyReservationDetails', {
                      reservationId: item.reservationId,
                    })
                  }
                  style={({ pressed }) => [
                    styles.card,
                    pressed && styles.cardPressed,
                  ]}
                >
                  <View style={styles.topRow}>
                    <View style={styles.headerMetaWrap}>
                      <Text style={styles.resId}>
                        Reservation #{item.reservationId}
                      </Text>
                      <Text style={styles.metaText}>
                        {formatCustomerLabel(item.customerId, item.customerName)}
                      </Text>
                    </View>
                    <View
                      style={[styles.badge, { backgroundColor: badge.bg }]}
                    >
                      <Text style={[styles.badgeText, { color: badge.text }]}>
                        {item.status}
                      </Text>
                    </View>
                  </View>

                  {item.createdAt ? (
                    <Text style={styles.dateText}>
                      Created: {item.createdAt.replace('T', ' ').slice(0, 19)}{' '}
                      UTC
                    </Text>
                  ) : null}

                  <View style={styles.divider} />

                  {item.items.map((line) => (
                    <View key={line.itemId} style={styles.itemRow}>
                      <Text style={styles.itemText}>
                        {formatMedicineLabel(line.medicineId, line.medicineName)}{' '}
                        × {line.quantity} (@ {formatEtb(line.unitPrice)})
                      </Text>
                      <Text style={styles.itemPrice}>
                        {formatEtb(line.totalPrice)}
                      </Text>
                    </View>
                  ))}

                  <View style={styles.totalRow}>
                    <Text style={styles.totalLabel}>Total</Text>
                    <Text style={styles.totalValue}>
                      {formatEtb(orderTotal)}
                    </Text>
                  </View>

                  <Text style={styles.tapHint}>View details & actions →</Text>
                </Pressable>
              );
            }}
            ListEmptyComponent={
              <View style={styles.emptyCard}>
                <Text style={styles.emptyTitle}>
                  {errorMessage
                    ? 'Unable to Load Reservations'
                    : 'No Reservations Found'}
                </Text>
                <Text style={styles.emptyDesc}>
                  {errorMessage
                    ? 'Could not retrieve reservations. Check your connection and try again.'
                    : selectedFilter === 'ALL'
                      ? 'No customer reservations have been received yet.'
                      : `No ${selectedFilter.toLowerCase()} reservations found.`}
                </Text>
                {errorMessage ? (
                  <View style={styles.retryWrap}>
                    <PrimaryButton
                      title="Retry"
                      variant="secondary"
                      onPress={() => {
                        void loadReservations(selectedFilter, false);
                      }}
                    />
                  </View>
                ) : null}
              </View>
            }
          />
        )}
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: COLORS.background,
  },
  filterBarWrap: {
    backgroundColor: COLORS.surface,
    borderBottomWidth: 1,
    borderBottomColor: COLORS.borderSubtle,
  },
  filterBar: {
    paddingHorizontal: 12,
    paddingVertical: 10,
    gap: 6,
    alignItems: 'center',
  },
  filterChip: {
    paddingHorizontal: 11,
    paddingVertical: 7,
    borderRadius: 999,
    backgroundColor: COLORS.background,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    flexShrink: 0,
  },
  filterChipActive: {
    backgroundColor: COLORS.primary,
    borderColor: COLORS.primary,
  },
  filterText: {
    fontSize: 12,
    fontWeight: '600',
    color: COLORS.textMuted,
  },
  filterTextActive: {
    color: COLORS.white,
  },
  container: {
    flex: 1,
    paddingHorizontal: 16,
    paddingTop: 14,
  },
  centerState: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 10,
  },
  stateText: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
  listContent: {
    paddingBottom: 24,
  },
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 12,
    padding: 16,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    marginBottom: 12,
  },
  cardPressed: {
    backgroundColor: COLORS.primaryLight,
    borderColor: COLORS.primaryBorder,
  },
  topRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: 10,
  },
  headerMetaWrap: {
    flex: 1,
    minWidth: 0,
  },
  resId: {
    fontSize: 16,
    fontWeight: '700',
    color: COLORS.text,
  },
  metaText: {
    fontSize: 13,
    color: COLORS.textMuted,
    marginTop: 2,
  },
  badge: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
  },
  badgeText: {
    fontSize: 12,
    fontWeight: '700',
  },
  dateText: {
    fontSize: 12,
    color: COLORS.textMuted,
    marginTop: 6,
  },
  divider: {
    height: 1,
    backgroundColor: COLORS.borderSubtle,
    marginVertical: 10,
  },
  itemRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginBottom: 4,
    gap: 8,
  },
  itemText: {
    flex: 1,
    fontSize: 14,
    color: COLORS.text,
  },
  itemPrice: {
    fontSize: 14,
    fontWeight: '600',
    color: COLORS.text,
  },
  totalRow: {
    marginTop: 8,
    paddingTop: 8,
    borderTopWidth: 1,
    borderTopColor: COLORS.borderSubtle,
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  totalLabel: {
    fontSize: 14,
    fontWeight: '700',
    color: COLORS.text,
  },
  totalValue: {
    fontSize: 15,
    fontWeight: '700',
    color: COLORS.primary,
  },
  tapHint: {
    marginTop: 10,
    fontSize: 13,
    fontWeight: '700',
    color: COLORS.primary,
  },
  emptyCard: {
    backgroundColor: COLORS.surface,
    borderRadius: 12,
    padding: 20,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    alignItems: 'center',
  },
  emptyTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 6,
  },
  emptyDesc: {
    fontSize: 14,
    lineHeight: 20,
    color: COLORS.textMuted,
    textAlign: 'center',
  },
  retryWrap: {
    width: '100%',
    marginTop: 14,
  },
});
