import React, { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../auth/AuthContext';
import { AuthScreenLayout } from '../components/AuthScreenLayout';
import { ErrorBanner } from '../components/ErrorBanner';
import { FormInput } from '../components/FormInput';
import { PrimaryButton } from '../components/PrimaryButton';
import { COLORS } from '../theme/colors';
import { RootStackParamList } from '../types/navigation';
import {
  AUTH_LIMITS,
  validateEmail,
  validateRegisterPassword,
  validateRequired,
} from '../utils/authValidation';

type Props = NativeStackScreenProps<RootStackParamList, 'PharmacyRegister'>;

export function PharmacyRegisterScreen({ navigation }: Props) {
  const { registerPharmacy } = useAuth();
  const [username, setUsername] = useState('');
  const [loginEmail, setLoginEmail] = useState('');
  const [password, setPassword] = useState('');
  const [pharmacyName, setPharmacyName] = useState('');
  const [address, setAddress] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [contactEmail, setContactEmail] = useState('');
  const [openingHours, setOpeningHours] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [errors, setErrors] = useState<Record<string, string | null>>({});

  const clearError = (field: string) => {
    if (serverError) setServerError(null);
    if (errors[field]) {
      setErrors((prev) => ({ ...prev, [field]: null }));
    }
  };

  const handleRegister = async () => {
    setServerError(null);
    const nextErrors = {
      username: validateRequired(username, 'Username', AUTH_LIMITS.USERNAME_MAX),
      loginEmail: validateEmail(loginEmail, 'Login email'),
      password: validateRegisterPassword(password),
      pharmacyName: validateRequired(
        pharmacyName,
        'Pharmacy name',
        AUTH_LIMITS.PHARMACY_NAME_MAX
      ),
      address: validateRequired(address, 'Address', AUTH_LIMITS.ADDRESS_MAX),
      phoneNumber: validateRequired(phoneNumber, 'Phone number', AUTH_LIMITS.PHONE_MAX),
      contactEmail: validateEmail(contactEmail, 'Public contact email'),
      openingHours: validateRequired(
        openingHours,
        'Opening hours',
        AUTH_LIMITS.OPENING_HOURS_MAX
      ),
    };
    setErrors(nextErrors);

    if (Object.values(nextErrors).some(Boolean)) {
      return;
    }

    setIsSubmitting(true);
    try {
      await registerPharmacy({
        username: username.trim(),
        loginEmail: loginEmail.trim(),
        password,
        pharmacyName: pharmacyName.trim(),
        address: address.trim(),
        phoneNumber: phoneNumber.trim(),
        contactEmail: contactEmail.trim(),
        openingHours: openingHours.trim(),
      });
    } catch (error) {
      setServerError(
        error instanceof Error
          ? error.message
          : 'Unable to complete pharmacy registration. Please try again.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <AuthScreenLayout
      badge="Pharmacy"
      title="Register Your Pharmacy"
      subtitle="Create a pharmacy owner account to publish your stock and manage reservations."
    >
      <ErrorBanner message={serverError} />

      <FormInput
        label="Username"
        placeholder="e.g. citycare_admin"
        autoCapitalize="none"
        autoCorrect={false}
        editable={!isSubmitting}
        value={username}
        onChangeText={(t) => {
          setUsername(t);
          clearError('username');
        }}
        error={errors.username}
      />

      <FormInput
        label="Login Email"
        placeholder="Private account login email"
        autoCapitalize="none"
        autoCorrect={false}
        keyboardType="email-address"
        editable={!isSubmitting}
        value={loginEmail}
        onChangeText={(t) => {
          setLoginEmail(t);
          clearError('loginEmail');
        }}
        error={errors.loginEmail}
      />

      <FormInput
        label="Password"
        placeholder="At least 8 characters"
        isPassword
        autoCapitalize="none"
        editable={!isSubmitting}
        value={password}
        onChangeText={(t) => {
          setPassword(t);
          clearError('password');
        }}
        error={errors.password}
      />

      <FormInput
        label="Pharmacy Name"
        placeholder="e.g. City Care Pharmacy"
        editable={!isSubmitting}
        value={pharmacyName}
        onChangeText={(t) => {
          setPharmacyName(t);
          clearError('pharmacyName');
        }}
        error={errors.pharmacyName}
      />

      <FormInput
        label="Address"
        placeholder="e.g. 12 Bole Road, Addis Ababa"
        editable={!isSubmitting}
        value={address}
        onChangeText={(t) => {
          setAddress(t);
          clearError('address');
        }}
        error={errors.address}
      />

      <FormInput
        label="Phone Number"
        placeholder="e.g. +251115550101"
        keyboardType="phone-pad"
        editable={!isSubmitting}
        value={phoneNumber}
        onChangeText={(t) => {
          setPhoneNumber(t);
          clearError('phoneNumber');
        }}
        error={errors.phoneNumber}
      />

      <FormInput
        label="Public Contact Email"
        placeholder="e.g. contact@citycare.com"
        autoCapitalize="none"
        autoCorrect={false}
        keyboardType="email-address"
        editable={!isSubmitting}
        value={contactEmail}
        onChangeText={(t) => {
          setContactEmail(t);
          clearError('contactEmail');
        }}
        error={errors.contactEmail}
      />

      <FormInput
        label="Opening Hours"
        placeholder="e.g. 08:00 - 22:00"
        editable={!isSubmitting}
        value={openingHours}
        onChangeText={(t) => {
          setOpeningHours(t);
          clearError('openingHours');
        }}
        error={errors.openingHours}
      />

      <View style={styles.submitWrap}>
        <PrimaryButton
          title="Register Pharmacy"
          onPress={handleRegister}
          loading={isSubmitting}
          disabled={isSubmitting}
        />
      </View>

      <View style={styles.footerRow}>
        <Text style={styles.footerText}>Already registered? </Text>
        <Pressable
          onPress={() => navigation.navigate('PharmacyLogin')}
          disabled={isSubmitting}
        >
          <Text style={styles.linkText}>Sign In</Text>
        </Pressable>
      </View>
    </AuthScreenLayout>
  );
}

const styles = StyleSheet.create({
  submitWrap: {
    marginTop: 6,
  },
  footerRow: {
    marginTop: 18,
    flexDirection: 'row',
    justifyContent: 'center',
    alignItems: 'center',
  },
  footerText: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
  linkText: {
    fontSize: 14,
    fontWeight: '700',
    color: COLORS.primary,
  },
});
