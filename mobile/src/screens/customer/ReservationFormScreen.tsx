import React, { useRef, useState } from 'react';
import {
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { ErrorBanner } from '../../components/ErrorBanner';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { reservationService } from '../../services/reservationService';
import { COLORS } from '../../theme/colors';
import { ReservationResponse } from '../../types/api';
import { CustomerStackParamList } from '../../types/navigation';
import { formatEtb } from '../../utils/formatting';

type Props = NativeStackScreenProps<CustomerStackParamList, 'ReservationForm'>;

export function ReservationFormScreen({ navigation, route }: Props) {
  const { medicine } = route.params;
  const { token, signOut } = useAuth();

  const [quantityText, setQuantityText] = useState('1');
  const [quantityError, setQuantityError] = useState<string | null>(null);
  const [serverError, setServerError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [createdReservation, setCreatedReservation] =
    useState<ReservationResponse | null>(null);

  const submittingRef = useRef(false);

  const parsedQty = Number.parseInt(quantityText.trim(), 10);
  const isValidPositiveInt =
    /^\d+$/.test(quantityText.trim()) &&
    Number.isSafeInteger(parsedQty) &&
    parsedQty >= 1;
  const effectiveQty = isValidPositiveInt ? parsedQty : 0;
  const estimatedTotal = formatEtb(medicine.price * effectiveQty);

  const validateQuantity = (raw: string): number | null => {
    const trimmed = raw.trim();
    if (!trimmed || !/^\d+$/.test(trimmed)) {
      setQuantityError('Enter a valid whole number quantity (at least 1).');
      return null;
    }
    const qty = Number.parseInt(trimmed, 10);
    if (!Number.isSafeInteger(qty) || qty < 1) {
      setQuantityError('Quantity must be at least 1.');
      return null;
    }
    if (qty > medicine.availableQuantity) {
      setQuantityError(
        `Quantity cannot exceed available stock (${medicine.availableQuantity}).`
      );
      return null;
    }
    setQuantityError(null);
    return qty;
  };

  const handleStep = (delta: number) => {
    const base = isValidPositiveInt ? parsedQty : 1;
    const next = Math.max(
      1,
      Math.min(medicine.availableQuantity, base + delta)
    );
    setQuantityText(String(next));
    setQuantityError(null);
    if (serverError) setServerError(null);
  };

  const handleSubmit = async () => {
    if (submittingRef.current || isSubmitting) {
      return;
    }
    setServerError(null);

    if (medicine.isPrototype) {
      setServerError(
        'This pharmacy is a prototype listing and cannot accept live reservations. Please choose a registered pharmacy.'
      );
      return;
    }
    if (medicine.medicineId <= 0 || medicine.pharmacyId <= 0) {
      setServerError('Invalid medicine or pharmacy selection.');
      return;
    }
    if (!token) {
      setServerError('Your session has expired. Please sign in again.');
      return;
    }

    const validQty = validateQuantity(quantityText);
    if (validQty === null) {
      return;
    }

    submittingRef.current = true;
    setIsSubmitting(true);

    try {
      const created = await reservationService.createReservation(token, {
        pharmacyId: medicine.pharmacyId,
        items: [{ medicineId: medicine.medicineId, quantity: validQty }],
      });
      setCreatedReservation(created);
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        setServerError('Your session has expired. Please sign in again.');
        void signOut();
      } else {
        setServerError(
          error instanceof Error
            ? error.message
            : 'Unable to submit reservation. Please try again.'
        );
      }
    } finally {
      submittingRef.current = false;
      setIsSubmitting(false);
    }
  };

  if (createdReservation) {
    const confirmedItem = createdReservation.items[0];
    const confirmedTotal = confirmedItem
      ? formatEtb(confirmedItem.totalPrice)
      : estimatedTotal;

    return (
      <SafeAreaView style={styles.safeArea} edges={['bottom']}>
        <ScrollView
          contentContainerStyle={styles.container}
          showsVerticalScrollIndicator={false}
        >
          <View style={styles.card}>
            <View style={styles.successBadge}>
              <Text style={styles.successBadgeText}>
                {createdReservation.status}
              </Text>
            </View>
            <Text style={styles.title}>Reservation Request Submitted</Text>
            <Text style={styles.subtitle}>
              Your reservation is currently {createdReservation.status} and
              waiting for the pharmacy to review and approve it.
            </Text>

            <View style={styles.summaryBox}>
              <SummaryRow
                label="Reservation ID"
                value={`#${createdReservation.reservationId}`}
              />
              <SummaryRow label="Medicine" value={medicine.medicineName} />
              <SummaryRow label="Pharmacy" value={medicine.pharmacyName} />
              <SummaryRow
                label="Quantity"
                value={String(confirmedItem?.quantity ?? effectiveQty)}
              />
              <SummaryRow label="Estimated Total" value={confirmedTotal} />
              <SummaryRow label="Status" value={createdReservation.status} />
            </View>

            <View style={styles.confirmActions}>
              <PrimaryButton
                title="View My Reservations"
                onPress={() => navigation.replace('CustomerReservations')}
              />
              <PrimaryButton
                title="Back to Medicine Search"
                variant="secondary"
                onPress={() => navigation.goBack()}
              />
            </View>
          </View>
        </ScrollView>
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      >
        <ScrollView
          contentContainerStyle={styles.container}
          keyboardShouldPersistTaps="handled"
          showsVerticalScrollIndicator={false}
        >
          <View style={styles.card}>
            <Text style={styles.title}>{medicine.medicineName}</Text>
            <Text style={styles.subtitle}>
              {medicine.pharmacyName} •{' '}
              {medicine.pharmacyAddress || 'Address unavailable'}
            </Text>

            <View style={styles.metaGrid}>
              <View style={styles.metaBox}>
                <Text style={styles.metaLabel}>Unit Price</Text>
                <Text style={styles.metaValue}>
                  {formatEtb(medicine.price)}
                </Text>
              </View>
              <View style={styles.metaBox}>
                <Text style={styles.metaLabel}>Available Stock</Text>
                <Text style={styles.metaValue}>
                  {medicine.availableQuantity}
                </Text>
              </View>
            </View>

            <ErrorBanner
              message={
                medicine.isPrototype
                  ? 'This pharmacy is a prototype listing and cannot accept live reservations. Please choose a registered pharmacy.'
                  : serverError
              }
            />

            <Text style={styles.inputLabel}>Quantity</Text>
            <View style={styles.stepperRow}>
              <Pressable
                onPress={() => handleStep(-1)}
                disabled={isSubmitting || effectiveQty <= 1}
                style={({ pressed }) => [
                  styles.stepBtn,
                  (isSubmitting || effectiveQty <= 1) && styles.disabledBtn,
                  pressed && styles.pressed,
                ]}
                accessibilityRole="button"
                accessibilityLabel="Decrease quantity"
              >
                <Text style={styles.stepBtnText}>−</Text>
              </Pressable>

              <TextInput
                style={[
                  styles.qtyInput,
                  Boolean(quantityError) && styles.qtyInputError,
                ]}
                keyboardType="number-pad"
                value={quantityText}
                editable={!isSubmitting}
                onChangeText={(text) => {
                  setQuantityText(text);
                  if (quantityError) setQuantityError(null);
                  if (serverError) setServerError(null);
                }}
              />

              <Pressable
                onPress={() => handleStep(1)}
                disabled={
                  isSubmitting || effectiveQty >= medicine.availableQuantity
                }
                style={({ pressed }) => [
                  styles.stepBtn,
                  (isSubmitting ||
                    effectiveQty >= medicine.availableQuantity) &&
                    styles.disabledBtn,
                  pressed && styles.pressed,
                ]}
                accessibilityRole="button"
                accessibilityLabel="Increase quantity"
              >
                <Text style={styles.stepBtnText}>+</Text>
              </Pressable>
            </View>
            {quantityError ? (
              <Text style={styles.errorText}>{quantityError}</Text>
            ) : null}

            <View style={styles.summaryBox}>
              <Text style={styles.summaryTitle}>Confirmation Summary</Text>
              <SummaryRow label="Medicine" value={medicine.medicineName} />
              <SummaryRow label="Pharmacy" value={medicine.pharmacyName} />
              <SummaryRow
                label="Quantity"
                value={isValidPositiveInt ? String(effectiveQty) : '—'}
              />
              <SummaryRow label="Estimated Total" value={estimatedTotal} />
            </View>

            <PrimaryButton
              title="Submit Reservation"
              onPress={handleSubmit}
              loading={isSubmitting}
              disabled={
                isSubmitting ||
                medicine.isPrototype ||
                medicine.availableQuantity <= 0
              }
            />
          </View>
        </ScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

function SummaryRow({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.summaryRow}>
      <Text style={styles.summaryLabel}>{label}</Text>
      <Text style={styles.summaryValue}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: COLORS.background,
  },
  flex: {
    flex: 1,
  },
  container: {
    flexGrow: 1,
    padding: 20,
  },
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 14,
    padding: 18,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
  },
  title: {
    fontSize: 22,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 4,
  },
  subtitle: {
    fontSize: 14,
    lineHeight: 20,
    color: COLORS.textMuted,
    marginBottom: 16,
  },
  metaGrid: {
    flexDirection: 'row',
    gap: 10,
    marginBottom: 16,
  },
  metaBox: {
    flex: 1,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    padding: 12,
  },
  metaLabel: {
    fontSize: 12,
    color: COLORS.textMuted,
    fontWeight: '600',
    marginBottom: 2,
  },
  metaValue: {
    fontSize: 18,
    fontWeight: '700',
    color: COLORS.primaryDark,
  },
  inputLabel: {
    fontSize: 14,
    fontWeight: '600',
    color: COLORS.text,
    marginBottom: 8,
  },
  stepperRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    marginBottom: 8,
  },
  stepBtn: {
    width: 46,
    height: 46,
    borderRadius: 10,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stepBtnText: {
    fontSize: 22,
    fontWeight: '700',
    color: COLORS.primary,
  },
  qtyInput: {
    flex: 1,
    height: 46,
    backgroundColor: COLORS.surface,
    borderWidth: 1,
    borderColor: COLORS.border,
    borderRadius: 10,
    textAlign: 'center',
    fontSize: 16,
    fontWeight: '700',
    color: COLORS.text,
  },
  qtyInputError: {
    borderColor: COLORS.error,
    backgroundColor: COLORS.errorBg,
  },
  errorText: {
    fontSize: 12,
    color: COLORS.error,
    marginBottom: 10,
  },
  disabledBtn: {
    opacity: 0.45,
  },
  pressed: {
    opacity: 0.8,
  },
  summaryBox: {
    backgroundColor: COLORS.background,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    borderRadius: 10,
    padding: 14,
    marginTop: 10,
    marginBottom: 18,
    gap: 8,
    overflow: 'hidden',
  },
  summaryTitle: {
    fontSize: 14,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 2,
  },
  summaryRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: 12,
    width: '100%',
  },
  summaryLabel: {
    fontSize: 14,
    color: COLORS.textMuted,
    flexShrink: 0,
    maxWidth: '42%',
  },
  summaryValue: {
    flex: 1,
    flexShrink: 1,
    minWidth: 0,
    textAlign: 'right',
    fontSize: 14,
    fontWeight: '700',
    color: COLORS.text,
  },
  successBadge: {
    alignSelf: 'flex-start',
    backgroundColor: '#FEF3C7',
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
    marginBottom: 10,
  },
  successBadgeText: {
    color: '#92400E',
    fontSize: 12,
    fontWeight: '700',
  },
  confirmActions: {
    gap: 10,
  },
});
