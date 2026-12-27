import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { COLORS } from '../theme/colors';
import { isOfflineErrorMessage } from '../utils/apiErrors';

export function ErrorBanner({ message }: { message: string | null }) {
  if (!message) {
    return null;
  }
  const isOffline = isOfflineErrorMessage(message);

  return (
    <View
      style={[styles.banner, isOffline && styles.offlineBanner]}
      accessibilityRole="alert"
      accessibilityLiveRegion="polite"
    >
      {isOffline ? (
        <Text style={styles.offlineHeading}>Connection issue</Text>
      ) : null}
      <Text style={[styles.text, isOffline && styles.offlineText]}>
        {message}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    backgroundColor: COLORS.errorBg,
    borderWidth: 1,
    borderColor: '#FCA5A5',
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    marginBottom: 14,
  },
  offlineBanner: {
    backgroundColor: '#FFFBEB',
    borderColor: '#FCD34D',
  },
  offlineHeading: {
    color: '#92400E',
    fontSize: 12,
    fontWeight: '700',
    marginBottom: 2,
    textTransform: 'uppercase',
    letterSpacing: 0.3,
  },
  text: {
    color: COLORS.error,
    fontSize: 13,
    lineHeight: 19,
    fontWeight: '600',
  },
  offlineText: {
    color: '#78350F',
  },
});
