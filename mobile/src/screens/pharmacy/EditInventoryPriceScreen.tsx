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
import { COLORS } from '../../theme/colors';
import { PharmacyStackParamList } from '../../types/navigation';
import { formatEtb } from '../../utils/formatting';

type Props = NativeStackScreenProps<
  PharmacyStackParamList,
  'EditInventoryPrice'
>;

const MAX_PRICE = 99999999.99;

export function EditInventoryPriceScreen({ navigation, route }: Props) {
  const { item } = route.params;
  const { token, signOut } = useAuth();

  const [priceText, setPriceText] = useState(item.price.toFixed(2));
  const [priceError, setPriceError] = useState<string | null>(null);
  const [serverError, setServerError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const submittingRef = useRef(false);

  const handleSave = async () => {
    if (submittingRef.current || isSubmitting) {
      return;
    }
    setServerError(null);

    const trimmed = priceText.trim();
    const parsed = Number(trimmed);
    if (
      !trimmed ||
      !Number.isFinite(parsed) ||
      !/^\d+(\.\d{1,2})?$/.test(trimmed) ||
      parsed <= 0
    ) {
      setPriceError('Enter a valid positive price (up to 2 decimal places).');
      return;
    }
    if (parsed > MAX_PRICE) {
      setPriceError('Price exceeds the maximum allowed amount.');
      return;
    }
    setPriceError(null);

    if (!token) {
      setServerError('Your session has expired. Please sign in again.');
      return;
    }

    submittingRef.current = true;
    setIsSubmitting(true);
    try {
      const updated = await pharmacyInventoryService.updatePrice(
        token,
        item.medicineId,
        {
          price: Number(parsed.toFixed(2)),
        }
      );
      Alert.alert(
        'Price Updated',
        `${item.medicineName} price is now ${formatEtb(updated.price)}.`,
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
            : 'Unable to update medicine price.'
        );
      }
    } finally {
      submittingRef.current = false;
      setIsSubmitting(false);
    }
  };

  return (
    <AuthScreenLayout
      badge="Update Price"
      title={item.medicineName}
      subtitle={`Current selling price: ${formatEtb(item.price)}`}
    >
      <ErrorBanner message={serverError} />

      <FormInput
        label="New Selling Price (ETB)"
        placeholder="e.g. 38.25"
        keyboardType="decimal-pad"
        editable={!isSubmitting}
        value={priceText}
        onChangeText={(t) => {
          setPriceText(t);
          if (priceError) setPriceError(null);
          if (serverError) setServerError(null);
        }}
        error={priceError}
      />

      <View style={styles.submitWrap}>
        <PrimaryButton
          title="Save New Price"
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
