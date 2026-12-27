import React, { useRef, useState } from 'react';
import { Alert, StyleSheet, View } from 'react-native';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { AuthScreenLayout } from '../../components/AuthScreenLayout';
import { ErrorBanner } from '../../components/ErrorBanner';
import { FormInput } from '../../components/FormInput';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { pharmacyInventoryService } from '../../services/pharmacyInventoryService';
import { PharmacyStackParamList } from '../../types/navigation';

type Props = NativeStackScreenProps<
  PharmacyStackParamList,
  'EditInventoryStock'
>;

export function EditInventoryStockScreen({ navigation, route }: Props) {
  const { item } = route.params;
  const { token, signOut } = useAuth();

  const [quantityText, setQuantityText] = useState(
    String(item.quantityAvailable)
  );
  const [quantityError, setQuantityError] = useState<string | null>(null);
  const [serverError, setServerError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const submittingRef = useRef(false);

  const handleSave = async () => {
    if (submittingRef.current || isSubmitting) {
      return;
    }
    setServerError(null);

    const trimmed = quantityText.trim();
    const parsed = Number.parseInt(trimmed, 10);
    if (
      !trimmed ||
      !/^\d+$/.test(trimmed) ||
      !Number.isSafeInteger(parsed) ||
      parsed < 0
    ) {
      setQuantityError('Enter a valid nonnegative whole number quantity.');
      return;
    }
    setQuantityError(null);

    if (!token) {
      setServerError('Your session has expired. Please sign in again.');
      return;
    }

    submittingRef.current = true;
    setIsSubmitting(true);
    try {
      const updated = await pharmacyInventoryService.updateStock(
        token,
        item.medicineId,
        {
          quantityAvailable: parsed,
        }
      );
      Alert.alert(
        'Stock Updated',
        `${item.medicineName} available stock is now ${updated.quantityAvailable}.`,
        [{ text: 'OK', onPress: () => navigation.goBack() }]
      );
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        setServerError('Your session has expired. Please sign in again.');
        void signOut();
      } else {
        setServerError(
          error instanceof Error
            ? error.message
            : 'Unable to update stock quantity.'
        );
      }
    } finally {
      submittingRef.current = false;
      setIsSubmitting(false);
    }
  };

  return (
    <AuthScreenLayout
      badge="Update Stock"
      title={item.medicineName}
      subtitle={`Current stock: ${item.quantityAvailable}. Enter the exact new available quantity (not an increment).`}
    >
      <ErrorBanner message={serverError} />

      <FormInput
        label="New Exact Stock Quantity"
        placeholder="e.g. 27"
        keyboardType="number-pad"
        editable={!isSubmitting}
        value={quantityText}
        onChangeText={(t) => {
          setQuantityText(t);
          if (quantityError) setQuantityError(null);
          if (serverError) setServerError(null);
        }}
        error={quantityError}
      />

      <View style={styles.submitWrap}>
        <PrimaryButton
          title="Save Stock Quantity"
          onPress={handleSave}
          loading={isSubmitting}
          disabled={isSubmitting}
        />
      </View>
    </AuthScreenLayout>
  );
}

const styles = StyleSheet.create({
  submitWrap: {
    marginTop: 6,
  },
});
