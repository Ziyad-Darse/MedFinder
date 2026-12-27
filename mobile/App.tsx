import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { StatusBar } from 'expo-status-bar';
import {
  SafeAreaProvider,
  SafeAreaView,
} from 'react-native-safe-area-context';
import { AuthProvider } from './src/auth/AuthContext';
import { RootNavigator } from './src/navigation/RootNavigator';

const isDemoBuild = process.env.EXPO_PUBLIC_DEMO_MODE === 'true';

export default function App() {
  return (
    <SafeAreaProvider>
      <AuthProvider>
        <StatusBar style="dark" />
        {isDemoBuild ? (
          <SafeAreaView edges={['top']} style={styles.demoBanner}>
            <Text style={styles.demoBannerText}>
              DEMO BUILD — Prices and stock are synthetic, not real offers.
            </Text>
          </SafeAreaView>
        ) : null}
        <View style={styles.navigator}>
          <RootNavigator />
        </View>
      </AuthProvider>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  navigator: {
    flex: 1,
  },
  demoBanner: {
    backgroundColor: '#FEF3C7',
    borderBottomColor: '#FDE68A',
    borderBottomWidth: 1,
    paddingHorizontal: 12,
    paddingVertical: 8,
  },
  demoBannerText: {
    color: '#92400E',
    fontSize: 12,
    fontWeight: '700',
    textAlign: 'center',
  },
});
