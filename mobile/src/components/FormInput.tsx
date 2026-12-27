import React, { useState } from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  TextInputProps,
  View,
} from 'react-native';
import { COLORS } from '../theme/colors';

interface FormInputProps extends TextInputProps {
  label: string;
  error?: string | null;
  isPassword?: boolean;
}

export function FormInput({
  label,
  error,
  isPassword = false,
  style,
  ...rest
}: FormInputProps) {
  const [hidden, setHidden] = useState(isPassword);

  return (
    <View style={styles.wrapper}>
      <Text style={styles.label}>{label}</Text>
      <View style={[styles.inputRow, Boolean(error) && styles.inputRowError]}>
        <TextInput
          style={[styles.input, style]}
          placeholderTextColor="#94A3B8"
          secureTextEntry={isPassword && hidden}
          accessibilityLabel={rest.accessibilityLabel ?? label}
          accessibilityState={{
            disabled: rest.editable === false,
          }}
          {...rest}
        />
        {isPassword ? (
          <Pressable
            onPress={() => setHidden((prev) => !prev)}
            style={styles.toggleBtn}
            accessibilityRole="button"
            accessibilityLabel={hidden ? 'Show password' : 'Hide password'}
          >
            <Text style={styles.toggleText}>{hidden ? 'Show' : 'Hide'}</Text>
          </Pressable>
        ) : null}
      </View>
      {error ? <Text style={styles.errorText}>{error}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrapper: {
    marginBottom: 14,
  },
  label: {
    fontSize: 14,
    fontWeight: '600',
    color: COLORS.text,
    marginBottom: 6,
  },
  inputRow: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: COLORS.surface,
    borderWidth: 1,
    borderColor: COLORS.border,
    borderRadius: 10,
    paddingHorizontal: 14,
  },
  inputRowError: {
    borderColor: COLORS.error,
    backgroundColor: COLORS.errorBg,
  },
  input: {
    flex: 1,
    paddingVertical: 12,
    fontSize: 15,
    color: COLORS.text,
  },
  toggleBtn: {
    paddingLeft: 10,
    paddingVertical: 8,
  },
  toggleText: {
    color: COLORS.primary,
    fontSize: 13,
    fontWeight: '700',
  },
  errorText: {
    marginTop: 5,
    fontSize: 12,
    color: COLORS.error,
  },
});
