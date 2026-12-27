import React, { useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { AuthScreenLayout } from '../../components/AuthScreenLayout';
import { ErrorBanner } from '../../components/ErrorBanner';
import { FormInput } from '../../components/FormInput';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { medicineCatalogService } from '../../services/medicineCatalogService';
import { COLORS } from '../../theme/colors';
import { MedicineDto } from '../../types/api';
import { PharmacyStackParamList } from '../../types/navigation';

type Props = NativeStackScreenProps<PharmacyStackParamList, 'CreateMedicine'>;

const LIMITS = {
  NAME_MAX: 150,
  CATEGORY_MAX: 100,
  MANUFACTURER_MAX: 150,
  DESCRIPTION_MAX: 1000,
} as const;

export function CreateMedicineScreen({ navigation, route }: Props) {
  const { token, signOut } = useAuth();
  const [medicineName, setMedicineName] = useState(
    route.params?.initialName ?? ''
  );
  const [category, setCategory] = useState('');
  const [manufacturer, setManufacturer] = useState('');
  const [description, setDescription] = useState('');
  const [errors, setErrors] = useState<Record<string, string | null>>({});
  const [serverError, setServerError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [createdMedicine, setCreatedMedicine] = useState<MedicineDto | null>(
    null
  );
  const submittingRef = useRef(false);

  const clearError = (field: string) => {
    if (serverError) setServerError(null);
    if (errors[field]) setErrors((prev) => ({ ...prev, [field]: null }));
  };

  const handleCreate = async () => {
    if (submittingRef.current || isSubmitting) {
      return;
    }
    setServerError(null);

    const trimmedName = medicineName.trim();
    const trimmedCat = category.trim();
    const trimmedMfg = manufacturer.trim();
    const trimmedDesc = description.trim();

    const nextErrors: Record<string, string | null> = {
      medicineName: !trimmedName
        ? 'Medicine name is required.'
        : trimmedName.length > LIMITS.NAME_MAX
          ? `Medicine name must not exceed ${LIMITS.NAME_MAX} characters.`
          : null,
      category:
        trimmedCat.length > LIMITS.CATEGORY_MAX
          ? `Category must not exceed ${LIMITS.CATEGORY_MAX} characters.`
          : null,
      manufacturer:
        trimmedMfg.length > LIMITS.MANUFACTURER_MAX
          ? `Manufacturer must not exceed ${LIMITS.MANUFACTURER_MAX} characters.`
          : null,
      description:
        trimmedDesc.length > LIMITS.DESCRIPTION_MAX
          ? `Description must not exceed ${LIMITS.DESCRIPTION_MAX} characters.`
          : null,
    };
    setErrors(nextErrors);
    if (Object.values(nextErrors).some(Boolean)) {
      return;
    }

    if (!token) {
      setServerError('Your session has expired. Please sign in again.');
      return;
    }

    submittingRef.current = true;
    setIsSubmitting(true);
    try {
      const created = await medicineCatalogService.createCatalogMedicine(token, {
        medicineName: trimmedName,
        category: trimmedCat,
        manufacturer: trimmedMfg,
        description: trimmedDesc,
      });
      setCreatedMedicine(created);
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        setServerError('Your session has expired. Please sign in again.');
        void signOut();
      } else {
        setServerError(
          error instanceof Error
            ? error.message
            : 'Unable to create medicine catalog entry.'
        );
      }
    } finally {
      submittingRef.current = false;
      setIsSubmitting(false);
    }
  };

  if (createdMedicine) {
    return (
      <AuthScreenLayout
        badge="Catalog Created"
        title="Medicine Added to Catalog"
        subtitle="The medicine is now available in the shared catalog. Next, add it to your pharmacy's inventory with price and stock."
      >
        <View style={styles.summaryBox}>
          <Text style={styles.summaryTitle}>{createdMedicine.medicineName}</Text>
          <Text style={styles.summaryMeta}>
            ID: #{createdMedicine.medicineId}
            {createdMedicine.category ? ` • ${createdMedicine.category}` : ''}
            {createdMedicine.manufacturer
              ? ` • ${createdMedicine.manufacturer}`
              : ''}
          </Text>
        </View>
        <View style={styles.actions}>
          <PrimaryButton
            title="Add to My Inventory"
            onPress={() =>
              navigation.replace('AddInventory', { medicine: createdMedicine })
            }
          />
          <PrimaryButton
            title="Back to Catalog"
            variant="secondary"
            onPress={() => navigation.goBack()}
          />
        </View>
      </AuthScreenLayout>
    );
  }

  return (
    <AuthScreenLayout
      badge="Shared Catalog"
      title="Create Medicine"
      subtitle="Add a new medicine to the shared MedFinder catalog (before setting your pharmacy price and stock)."
    >
      <ErrorBanner message={serverError} />

      <FormInput
        label="Medicine Name *"
        placeholder="e.g. Ibuprofen 400mg"
        editable={!isSubmitting}
        value={medicineName}
        onChangeText={(t) => {
          setMedicineName(t);
          clearError('medicineName');
        }}
        error={errors.medicineName}
      />

      <FormInput
        label="Category"
        placeholder="e.g. Painkiller, Antibiotic"
        editable={!isSubmitting}
        value={category}
        onChangeText={(t) => {
          setCategory(t);
          clearError('category');
        }}
        error={errors.category}
      />

      <FormInput
        label="Manufacturer"
        placeholder="e.g. Julphar"
        editable={!isSubmitting}
        value={manufacturer}
        onChangeText={(t) => {
          setManufacturer(t);
          clearError('manufacturer');
        }}
        error={errors.manufacturer}
      />

      <FormInput
        label="Description"
        placeholder="Strength, dosage form, or notes"
        multiline
        numberOfLines={3}
        editable={!isSubmitting}
        value={description}
        onChangeText={(t) => {
          setDescription(t);
          clearError('description');
        }}
        error={errors.description}
      />

      <View style={styles.submitWrap}>
        <PrimaryButton
          title="Create Medicine"
          onPress={handleCreate}
          loading={isSubmitting}
          disabled={isSubmitting}
        />
      </View>
    </AuthScreenLayout>
  );
}

const styles = StyleSheet.create({
  summaryBox: {
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    padding: 14,
    marginBottom: 18,
  },
  summaryTitle: {
    fontSize: 17,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 4,
  },
  summaryMeta: {
    fontSize: 13,
    color: COLORS.textMuted,
  },
  actions: {
    gap: 10,
  },
  submitWrap: {
    marginTop: 6,
  },
});
