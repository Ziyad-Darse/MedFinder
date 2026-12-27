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

type Props = NativeStackScreenProps<RootStackParamList, 'CustomerRegister'>;

export function CustomerRegisterScreen({ navigation }: Props) {
  const { registerCustomer } = useAuth();
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [address, setAddress] = useState('');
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
      email: validateEmail(email, 'Email'),
      password: validateRegisterPassword(password),
      phoneNumber: validateRequired(phoneNumber, 'Phone number', AUTH_LIMITS.PHONE_MAX),
      address: validateRequired(address, 'Address', AUTH_LIMITS.ADDRESS_MAX),
    };
    setErrors(nextErrors);

    if (Object.values(nextErrors).some(Boolean)) {
      return;
    }

    setIsSubmitting(true);
    try {
      await registerCustomer({
        username: username.trim(),
        email: email.trim(),
        password,
        phoneNumber: phoneNumber.trim(),
        address: address.trim(),
      });
    } catch (error) {
      setServerError(
        error instanceof Error
          ? error.message
          : 'Unable to complete registration. Please try again.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <AuthScreenLayout
      badge="Customer"
      title="Create Customer Account"
      subtitle="Register to find medicines across nearby pharmacies and reserve stock."
    >
      <ErrorBanner message={serverError} />

      <FormInput
        label="Username"
        placeholder="e.g. abebe_bikila"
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
        label="Email"
        placeholder="e.g. abebe@example.com"
        autoCapitalize="none"
        autoCorrect={false}
        keyboardType="email-address"
        editable={!isSubmitting}
        value={email}
        onChangeText={(t) => {
          setEmail(t);
          clearError('email');
        }}
        error={errors.email}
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
        label="Phone Number"
        placeholder="e.g. +251911223344"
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
        label="Address"
        placeholder="e.g. Bole Subcity, Addis Ababa"
        editable={!isSubmitting}
        value={address}
        onChangeText={(t) => {
          setAddress(t);
          clearError('address');
        }}
        error={errors.address}
      />

      <View style={styles.submitWrap}>
        <PrimaryButton
          title="Register"
          onPress={handleRegister}
          loading={isSubmitting}
          disabled={isSubmitting}
        />
      </View>

      <View style={styles.footerRow}>
        <Text style={styles.footerText}>Already registered? </Text>
        <Pressable
          onPress={() => navigation.navigate('CustomerLogin')}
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
