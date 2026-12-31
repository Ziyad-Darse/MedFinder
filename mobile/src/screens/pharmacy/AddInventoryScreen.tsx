import React, { useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { AuthScreenLayout } from '../../components/AuthScreenLayout';
import { ErrorBanner } from '../../components/ErrorBanner';
import { FormInput } from '../../components/FormInput';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { pharmacyInventoryService } from '../../services/pharmacyInventoryService';
import { COLORS } from '../../theme/colors';
import { PharmacyStackParamList } from '../../types/navigation';

type Props = NativeStackScreenProps<PharmacyStackParamList, 'AddInventory'>;

const MAX_PRICE = 99999999.99;

export function AddInventoryScreen({ navigation, route }: Props) {
  const { medicine } = route.params;
  const { token, signOut } = useAuth();

  const [priceText, setPriceText] = useState('');
  const [quantityText, setQuantityText] = useState('0');
  const [errors, setErrors] = useState<{
    price?: string | null;
    quantity?: string | null;
  }>({});
  const [serverError, setServerError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const submittingRef = useRef(false);

  const handleAdd = async () => {
    if (submittingRef.current || isSubmitting) {
      return;
    }
    setServerError(null);

    const trimmedPrice = priceText.trim();
    const trimmedQty = quantityText.trim();
    const parsedPrice = Number(trimmedPrice);
    const parsedQty = Number.parseInt(trimmedQty, 10);

    const priceError =
      !trimmedPrice ||
      !Number.isFinite(parsedPrice) ||
      !/^\d+(\.\d{1,2})?$/.test(trimmedPrice) ||
      parsedPrice <= 0
        ? 'Enter a valid positive price (up to 2 decimal places).'
        : parsedPrice > MAX_PRICE
          ? 'Price exceeds the maximum allowed amount.'
          : null;

    const quantityError =
      !trimmedQty ||
      !/^\d+$/.test(trimmedQty) ||
      !Number.isSafeInteger(parsedQty) ||
      parsedQty < 0
        ? 'Enter a valid nonnegative whole number quantity.'
        : null;

    setErrors({ price: priceError, quantity: quantityError });
    if (priceError || quantityError) {
      return;
    }

    if (!token) {
      setServerError('Your session has expired. Please sign in again.');
      return;
    }

    submittingRef.current = true;
    setIsSubmitting(true);
    try {
      await pharmacyInventoryService.addInventory(token, {
        medicineId: medicine.medicineId,
        price: Number(parsedPrice.toFixed(2)),
        quantityAvailable: parsedQty,
      });
      navigation.popTo('PharmacyInventory');
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        setServerError('Your session has expired. Please sign in again.');
        void signOut();
      } else {
        setServerError(
          error instanceof Error
            ? error.message
            : 'Unable to add medicine to inventory.'
        );
      }
    } finally {
      submittingRef.current = false;
      setIsSubmitting(false);
    }
  };

  return (
    <AuthScreenLayout
      badge="Add Stock"
      title="Add to Pharmacy Inventory"
      subtitle="Set your selling price and initial available stock for this medicine."
    >
      <View style={styles.selectedBox}>
        <Text style={styles.selectedName}>{medicine.medicineName}</Text>
        <Text style={styles.selectedMeta}>
          ID: #{medicine.medicineId}
          {medicine.category ? ` • ${medicine.category}` : ''}
          {medicine.manufacturer ? ` • ${medicine.manufacturer}` : ''}
        </Text>
      </View>

      <ErrorBanner message={serverError} />

      <FormInput
        label="Selling Price (ETB)"
        placeholder="e.g. 35.50"
        keyboardType="decimal-pad"
        editable={!isSubmitting}
        value={priceText}
        onChangeText={(t) => {
          setPriceText(t);
          if (serverError) setServerError(null);
          if (errors.price) setErrors((p) => ({ ...p, price: null }));
        }}
        error={errors.price}
      />

      <FormInput
        label="Initial Stock Quantity"
        placeholder="e.g. 50"
        keyboardType="number-pad"
        editable={!isSubmitting}
        value={quantityText}
        onChangeText={(t) => {
          setQuantityText(t);
          if (serverError) setServerError(null);
          if (errors.quantity) setErrors((p) => ({ ...p, quantity: null }));
        }}
        error={errors.quantity}
      />

      <View style={styles.submitWrap}>
        <PrimaryButton
          title="Add to Inventory"
          onPress={handleAdd}
          loading={isSubmitting}
          disabled={isSubmitting}
        />
      </View>
    </AuthScreenLayout>
  );
}

const styles = StyleSheet.create({
  selectedBox: {
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    padding: 14,
    marginBottom: 16,
  },
  selectedName: {
    fontSize: 17,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 3,
  },
  selectedMeta: {
    fontSize: 13,
    color: COLORS.textMuted,
  },
  submitWrap: {
    marginTop: 6,
  },
});
