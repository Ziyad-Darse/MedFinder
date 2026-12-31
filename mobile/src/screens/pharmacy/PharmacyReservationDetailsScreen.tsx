import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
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
  'PharmacyReservationDetails'
>;

const STATUS_STYLES: Record<ReservationStatus, { bg: string; text: string }> =
  {
    PENDING: { bg: '#FEF3C7', text: '#92400E' },
    APPROVED: { bg: '#DCFCE7', text: '#166534' },
    REJECTED: { bg: '#FEE2E2', text: '#991B1B' },
    CANCELLED: { bg: '#F1F5F9', text: '#475569' },
  };

export function PharmacyReservationDetailsScreen({ route }: Props) {
  const { reservationId } = route.params;
  const { token, signOut } = useAuth();

  const [reservation, setReservation] = useState<ReservationResponse | null>(
    null
  );
  const [isLoading, setIsLoading] = useState(true);
  const [isActing, setIsActing] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const actingRef = useRef(false);

  const loadDetail = useCallback(async () => {
    if (!token) {
      setErrorMessage('Your session has expired. Please sign in again.');
      setIsLoading(false);
      return;
    }
    setIsLoading(true);
    setErrorMessage(null);
    try {
      const data = await pharmacyReservationService.getReservationById(
        token,
        reservationId
      );
      setReservation(data);
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        setErrorMessage('Your session has expired. Please sign in again.');
        void signOut();
      } else {
        setErrorMessage(
          error instanceof Error
            ? error.message
            : 'Unable to load reservation details.'
        );
      }
    } finally {
      setIsLoading(false);
    }
  }, [token, reservationId, signOut]);

  useEffect(() => {
    void loadDetail();
  }, [loadDetail]);

  const executeAction = async (action: 'approve' | 'reject') => {
    if (actingRef.current || isActing || !token) {
      return;
    }
    actingRef.current = true;
    setIsActing(true);
    setErrorMessage(null);
    setSuccessMessage(null);

    try {
      const updated =
        action === 'approve'
          ? await pharmacyReservationService.approveReservation(
              token,
              reservationId
            )
          : await pharmacyReservationService.rejectReservation(
              token,
              reservationId
            );
      setReservation((prev) =>
        prev
          ? {
              ...updated,
              customerName: updated.customerName ?? prev.customerName,
              pharmacyName: updated.pharmacyName ?? prev.pharmacyName,
              items: updated.items.map((line) => ({
                ...line,
                medicineName:
                  line.medicineName ??
                  prev.items.find((prevLine) => prevLine.medicineId === line.medicineId)
                    ?.medicineName,
              })),
            }
          : updated
      );
      setSuccessMessage(
        action === 'approve'
          ? 'Reservation approved and inventory updated by the backend.'
          : 'Reservation rejected.'
      );
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        setErrorMessage('Your session has expired. Please sign in again.');
        void signOut();
      } else {
        setErrorMessage(
          error instanceof Error
            ? error.message
            : `Unable to ${action} reservation.`
        );
      }
    } finally {
      actingRef.current = false;
      setIsActing(false);
    }
  };

  const confirmApprove = () => {
    Alert.alert(
      'Approve Reservation',
      'Approving this reservation will be processed by the backend and available inventory will be deducted atomically. Continue?',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Approve',
          onPress: () => {
            void executeAction('approve');
          },
        },
      ]
    );
  };

  const confirmReject = () => {
    Alert.alert(
      'Reject Reservation',
      'Are you sure you want to reject this pending reservation? This action cannot be undone.',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Reject',
          style: 'destructive',
          onPress: () => {
            void executeAction('reject');
          },
        },
      ]
    );
  };

  if (isLoading) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['bottom']}>
        <View style={styles.centerState}>
          <ActivityIndicator size="large" color={COLORS.primary} />
          <Text style={styles.stateText}>Loading reservation details...</Text>
        </View>
      </SafeAreaView>
    );
  }

  if (!reservation) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['bottom']}>
        <View style={styles.container}>
          <ErrorBanner message={errorMessage ?? 'Reservation not found.'} />
          <PrimaryButton
            title="Retry"
            variant="secondary"
            onPress={() => {
              void loadDetail();
            }}
          />
        </View>
      </SafeAreaView>
    );
  }

  const badge = STATUS_STYLES[reservation.status] ?? STATUS_STYLES.PENDING;
  const orderTotal = reservation.items.reduce(
    (sum, line) => sum + (line.totalPrice ?? 0),
    0
  );
  const isPending = reservation.status === 'PENDING';

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <ScrollView
        contentContainerStyle={styles.container}
        showsVerticalScrollIndicator={false}
      >
        <ErrorBanner message={errorMessage} />

        {successMessage ? (
          <View style={styles.successBanner}>
            <Text style={styles.successText}>{successMessage}</Text>
          </View>
        ) : null}

        <View style={styles.card}>
          <View style={styles.topRow}>
            <View style={styles.headerMetaWrap}>
              <Text style={styles.title}>
                Reservation #{reservation.reservationId}
              </Text>
              <Text style={styles.metaText}>
                {formatCustomerLabel(
                  reservation.customerId,
                  reservation.customerName
                )}
              </Text>
            </View>
            <View style={[styles.badge, { backgroundColor: badge.bg }]}>
              <Text style={[styles.badgeText, { color: badge.text }]}>
                {reservation.status}
              </Text>
            </View>
          </View>

          {reservation.createdAt ? (
            <Text style={styles.dateText}>
              Created: {reservation.createdAt.replace('T', ' ').slice(0, 19)}{' '}
              UTC
            </Text>
          ) : null}
          {reservation.updatedAt ? (
            <Text style={styles.dateText}>
              Updated: {reservation.updatedAt.replace('T', ' ').slice(0, 19)}{' '}
              UTC
            </Text>
          ) : null}

          <View style={styles.divider} />

          <Text style={styles.sectionTitle}>Requested Items</Text>
          {reservation.items.map((line) => (
            <View key={line.itemId} style={styles.itemCard}>
              <View style={styles.itemHeader}>
                <Text style={styles.itemTitle}>
                  {formatMedicineLabel(line.medicineId, line.medicineName)}
                </Text>
                <Text style={styles.itemTotal}>
                  {formatEtb(line.totalPrice)}
                </Text>
              </View>
              <Text style={styles.itemMeta}>
                Quantity: {line.quantity} • Unit Price:{' '}
                {formatEtb(line.unitPrice)}
              </Text>
            </View>
          ))}

          <View style={styles.totalRow}>
            <Text style={styles.totalLabel}>Total</Text>
            <Text style={styles.totalValue}>{formatEtb(orderTotal)}</Text>
          </View>
        </View>

        {isPending ? (
          <View style={styles.actionsCard}>
            <Text style={styles.noteText}>
              Approval validates stock availability and deducts inventory
              atomically on the backend.
            </Text>
            <PrimaryButton
              title="Approve Reservation"
              onPress={confirmApprove}
              loading={isActing}
              disabled={isActing}
            />
            <PrimaryButton
              title="Reject Reservation"
              variant="secondary"
              onPress={confirmReject}
              disabled={isActing}
            />
          </View>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: COLORS.background,
  },
  container: {
    flexGrow: 1,
    padding: 18,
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
  successBanner: {
    backgroundColor: '#DCFCE7',
    borderWidth: 1,
    borderColor: '#86EFAC',
    borderRadius: 10,
    padding: 12,
    marginBottom: 14,
  },
  successText: {
    color: '#166534',
    fontSize: 13,
    fontWeight: '700',
  },
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 14,
    padding: 18,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    marginBottom: 16,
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
  title: {
    fontSize: 20,
    fontWeight: '700',
    color: COLORS.text,
  },
  metaText: {
    fontSize: 14,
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
    marginVertical: 14,
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 10,
  },
  itemCard: {
    backgroundColor: COLORS.background,
    borderRadius: 10,
    padding: 12,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    marginBottom: 8,
  },
  itemHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: 10,
    marginBottom: 4,
  },
  itemTitle: {
    flex: 1,
    minWidth: 0,
    fontSize: 15,
    fontWeight: '700',
    color: COLORS.text,
  },
  itemTotal: {
    fontSize: 15,
    fontWeight: '700',
    color: COLORS.primary,
  },
  itemMeta: {
    fontSize: 13,
    color: COLORS.textMuted,
  },
  totalRow: {
    marginTop: 8,
    paddingTop: 10,
    borderTopWidth: 1,
    borderTopColor: COLORS.borderSubtle,
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  totalLabel: {
    fontSize: 15,
    fontWeight: '700',
    color: COLORS.text,
  },
  totalValue: {
    fontSize: 18,
    fontWeight: '700',
    color: COLORS.primary,
  },
  actionsCard: {
    backgroundColor: COLORS.surface,
    borderRadius: 14,
    padding: 16,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    gap: 10,
  },
  noteText: {
    fontSize: 13,
    lineHeight: 19,
    color: COLORS.textMuted,
    marginBottom: 4,
  },
});
