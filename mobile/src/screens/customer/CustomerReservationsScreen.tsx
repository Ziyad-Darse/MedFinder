import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  FlatList,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useAuth } from '../../auth/AuthContext';
import { ErrorBanner } from '../../components/ErrorBanner';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { reservationService } from '../../services/reservationService';
import { COLORS } from '../../theme/colors';
import { ReservationResponse, ReservationStatus } from '../../types/api';
import {
  formatEtb,
  formatMedicineLabel,
  formatPharmacyLabel,
  formatStatusLabel,
} from '../../utils/formatting';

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

export function CustomerReservationsScreen() {
  const { token, signOut } = useAuth();
  const [reservations, setReservations] = useState<ReservationResponse[]>([]);
  const [selectedFilter, setSelectedFilter] = useState<FilterOption>('ALL');
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [cancellingId, setCancellingId] = useState<number | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const cancellingRef = useRef(false);

  const loadReservations = useCallback(
    async (refresh = false) => {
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
        const data = await reservationService.getCustomerReservations(token);
        setReservations(data);
      } catch (error) {
        if (error instanceof ApiClientError && error.status === 401) {
          setErrorMessage('Your session has expired. Please sign in again.');
          void signOut();
        } else {
          setErrorMessage(
            error instanceof Error
              ? error.message
              : 'Unable to load reservations.'
          );
        }
      } finally {
        setIsLoading(false);
        setIsRefreshing(false);
      }
    },
    [token, signOut]
  );

  useEffect(() => {
    void loadReservations(false);
  }, [loadReservations]);

  const filteredReservations = useMemo(() => {
    if (selectedFilter === 'ALL') {
      return reservations;
    }
    return reservations.filter((item) => item.status === selectedFilter);
  }, [reservations, selectedFilter]);

  const executeCancel = async (reservationId: number) => {
    if (cancellingRef.current || cancellingId !== null) {
      return;
    }
    if (!token) {
      setErrorMessage('Your session has expired. Please sign in again.');
      return;
    }

    cancellingRef.current = true;
    setCancellingId(reservationId);
    setErrorMessage(null);
    setSuccessMessage(null);

    try {
      const updated = await reservationService.cancelReservation(
        token,
        reservationId
      );
      setReservations((prev) =>
        prev.map((item) =>
          item.reservationId === reservationId
            ? {
                ...updated,
                pharmacyName: updated.pharmacyName ?? item.pharmacyName,
                customerName: updated.customerName ?? item.customerName,
                items: updated.items.map((line) => ({
                  ...line,
                  medicineName:
                    line.medicineName ??
                    item.items.find((prevLine) => prevLine.medicineId === line.medicineId)
                      ?.medicineName,
                })),
              }
            : item
        )
      );
      setSuccessMessage(
        `Reservation #${updated.reservationId} has been ${updated.status}.`
      );
      // Refresh full list from backend to stay synchronized
      await loadReservations(true);
    } catch (error) {
      if (error instanceof ApiClientError) {
        if (error.status === 401) {
          setErrorMessage('Your session has expired. Please sign in again.');
          void signOut();
        } else if (error.status === 403) {
          setErrorMessage(
            error.message ||
              'You do not have permission to cancel this reservation.'
          );
        } else if (error.status === 404) {
          setErrorMessage(error.message || 'Reservation was not found.');
        } else if (error.status === 409) {
          setErrorMessage(
            error.message ||
              'This reservation can no longer be cancelled in its current state.'
          );
        } else {
          setErrorMessage(error.message);
        }
      } else {
        setErrorMessage(
          error instanceof Error
            ? error.message
            : 'Unable to cancel reservation. Please try again.'
        );
      }
    } finally {
      cancellingRef.current = false;
      setCancellingId(null);
    }
  };

  const confirmCancel = (reservationId: number) => {
    Alert.alert(
      'Cancel Reservation',
      `Are you sure you want to cancel Reservation #${reservationId}? This action cannot be undone.`,
      [
        { text: 'Keep Reservation', style: 'cancel' },
        {
          text: 'Yes, Cancel',
          style: 'destructive',
          onPress: () => {
            void executeCancel(reservationId);
          },
        },
      ]
    );
  };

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

        {successMessage ? (
          <View style={styles.successBanner}>
            <Text style={styles.successText}>{successMessage}</Text>
          </View>
        ) : null}

        {isLoading ? (
          <View style={styles.centerState}>
            <ActivityIndicator size="large" color={COLORS.primary} />
            <Text style={styles.stateText}>Loading your reservations...</Text>
          </View>
        ) : (
          <FlatList
            data={filteredReservations}
            keyExtractor={(item) => String(item.reservationId)}
            refreshControl={
              <RefreshControl
                refreshing={isRefreshing}
                onRefresh={() => {
                  void loadReservations(true);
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
              const isCancellingThis = cancellingId === item.reservationId;
              const isPending = item.status === 'PENDING';

              return (
                <View style={styles.card}>
                  <View style={styles.topRow}>
                    <View style={styles.headerMetaWrap}>
                      <Text style={styles.resId}>
                        Reservation #{item.reservationId}
                      </Text>
                      <Text style={styles.metaText}>
                        {formatPharmacyLabel(item.pharmacyId, item.pharmacyName)}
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
                  {item.updatedAt ? (
                    <Text style={styles.dateText}>
                      Updated: {item.updatedAt.replace('T', ' ').slice(0, 19)}{' '}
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

                  {isPending ? (
                    <View style={styles.cancelWrap}>
                      <Pressable
                        onPress={() => confirmCancel(item.reservationId)}
                        disabled={cancellingId !== null}
                        style={({ pressed }) => [
                          styles.cancelBtn,
                          cancellingId !== null && styles.disabledBtn,
                          pressed && cancellingId === null && styles.pressed,
                        ]}
                      >
                        <Text style={styles.cancelBtnText}>
                          {isCancellingThis
                            ? 'Cancelling...'
                            : 'Cancel Reservation'}
                        </Text>
                      </Pressable>
                    </View>
                  ) : null}
                </View>
              );
            }}
            ListEmptyComponent={
              <View style={styles.emptyCard}>
                <Text style={styles.emptyTitle}>
                  {errorMessage
                    ? 'Unable to Load Reservations'
                    : selectedFilter === 'ALL'
                      ? 'No Reservations Yet'
                      : `No ${formatStatusLabel(selectedFilter)} Reservations`}
                </Text>
                <Text style={styles.emptyDesc}>
                  {selectedFilter === 'ALL'
                    ? 'Search for a medicine and tap Reserve to create your first reservation request.'
                    : 'Switch filters above or pull down to refresh.'}
                </Text>
                {errorMessage ? (
                  <View style={styles.retryWrap}>
                    <PrimaryButton
                      title="Retry"
                      variant="secondary"
                      onPress={() => {
                        void loadReservations(false);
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
  successBanner: {
    backgroundColor: '#DCFCE7',
    borderWidth: 1,
    borderColor: '#86EFAC',
    borderRadius: 10,
    padding: 12,
    marginBottom: 12,
  },
  successText: {
    color: '#166534',
    fontSize: 13,
    fontWeight: '700',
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
    marginTop: 4,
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
  cancelWrap: {
    marginTop: 12,
  },
  cancelBtn: {
    backgroundColor: COLORS.errorBg,
    borderWidth: 1,
    borderColor: '#FCA5A5',
    borderRadius: 8,
    paddingVertical: 10,
    alignItems: 'center',
  },
  cancelBtnText: {
    color: COLORS.error,
    fontSize: 13,
    fontWeight: '700',
  },
  pressed: {
    opacity: 0.8,
  },
  disabledBtn: {
    opacity: 0.55,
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
