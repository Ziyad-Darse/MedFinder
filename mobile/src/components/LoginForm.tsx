import React, { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useAuth } from '../auth/AuthContext';
import { COLORS } from '../theme/colors';
import { UserRole } from '../types/api';
import {
  AUTH_LIMITS,
  validateLoginPassword,
  validateRequired,
} from '../utils/authValidation';
import { AuthScreenLayout } from './AuthScreenLayout';
import { ErrorBanner } from './ErrorBanner';
import { FormInput } from './FormInput';
import { PrimaryButton } from './PrimaryButton';

interface LoginFormProps {
  expectedRole: UserRole;
  badge: string;
  title: string;
  subtitle: string;
  registerLinkLabel: string;
  onNavigateRegister: () => void;
  onSuccess?: () => void;
}

export function LoginForm({
  expectedRole,
  badge,
  title,
  subtitle,
  registerLinkLabel,
  onNavigateRegister,
  onSuccess,
}: LoginFormProps) {
  const { login } = useAuth();
  const [usernameOrEmail, setUsernameOrEmail] = useState('');
  const [password, setPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [errors, setErrors] = useState<{
    usernameOrEmail?: string | null;
    password?: string | null;
  }>({});

  const handleSubmit = async () => {
    setServerError(null);
    const identifierError = validateRequired(
      usernameOrEmail,
      'Username or email',
      AUTH_LIMITS.EMAIL_MAX
    );
    const passwordError = validateLoginPassword(password);

    setErrors({ usernameOrEmail: identifierError, password: passwordError });
    if (identifierError || passwordError) {
      return;
    }

    setIsSubmitting(true);
    try {
      await login(
        {
          usernameOrEmail: usernameOrEmail.trim(),
          password,
        },
        expectedRole
      );
      onSuccess?.();
    } catch (error) {
      setServerError(
        error instanceof Error ? error.message : 'Unable to sign in. Please try again.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <AuthScreenLayout badge={badge} title={title} subtitle={subtitle}>
      <ErrorBanner message={serverError} />

      <FormInput
        label="Email or Username"
        placeholder="Enter your email or username"
        autoCapitalize="none"
        autoCorrect={false}
        keyboardType="email-address"
        returnKeyType="next"
        editable={!isSubmitting}
        value={usernameOrEmail}
        onChangeText={(text) => {
          setUsernameOrEmail(text);
          if (serverError) setServerError(null);
          if (errors.usernameOrEmail) {
            setErrors((prev) => ({ ...prev, usernameOrEmail: null }));
          }
        }}
        error={errors.usernameOrEmail}
      />

      <FormInput
        label="Password"
        placeholder="Enter your password"
        isPassword
        autoCapitalize="none"
        returnKeyType="done"
        editable={!isSubmitting}
        value={password}
        onChangeText={(text) => {
          setPassword(text);
          if (serverError) setServerError(null);
          if (errors.password) {
            setErrors((prev) => ({ ...prev, password: null }));
          }
        }}
        error={errors.password}
      />

      <View style={styles.submitWrap}>
        <PrimaryButton
          title="Sign In"
          onPress={handleSubmit}
          loading={isSubmitting}
          disabled={isSubmitting}
        />
      </View>

      <View style={styles.footerRow}>
        <Text style={styles.footerText}>Don&apos;t have an account? </Text>
        <Pressable onPress={onNavigateRegister} disabled={isSubmitting}>
          <Text style={styles.linkText}>{registerLinkLabel}</Text>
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
    flexWrap: 'wrap',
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
