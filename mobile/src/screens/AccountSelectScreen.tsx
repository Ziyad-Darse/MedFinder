import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { COLORS } from '../theme/colors';
import { RootStackParamList } from '../types/navigation';

type Props = NativeStackScreenProps<RootStackParamList, 'AccountSelect'>;

export function AccountSelectScreen({ navigation }: Props) {
  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <ScrollView
        contentContainerStyle={styles.container}
        showsVerticalScrollIndicator={false}
      >
        <View style={styles.header}>
          <Text style={styles.title}>Choose Account Type</Text>
          <Text style={styles.subtitle}>
            Select how you want to sign in or register with MedFinder.
          </Text>
        </View>

        <Pressable
          onPress={() => navigation.navigate('CustomerLogin')}
          style={({ pressed }) => [styles.card, pressed && styles.cardPressed]}
        >
          <View style={styles.pill}>
            <Text style={styles.pillText}>CUSTOMER</Text>
          </View>
          <Text style={styles.cardTitle}>Customer Account</Text>
          <Text style={styles.cardDesc}>
            Search medicines, compare pharmacy prices, check availability, and
            request medicine reservations.
          </Text>
          <Text style={styles.cardAction}>Continue as Customer →</Text>
        </Pressable>

        <Pressable
          onPress={() => navigation.navigate('PharmacyLogin')}
          style={({ pressed }) => [styles.card, pressed && styles.cardPressed]}
        >
          <View style={styles.pill}>
            <Text style={styles.pillText}>PHARMACY</Text>
          </View>
          <Text style={styles.cardTitle}>Pharmacy Account</Text>
          <Text style={styles.cardDesc}>
            Manage your medicine catalog, set prices and stock quantities, and
            approve or reject customer reservations.
          </Text>
          <Text style={styles.cardAction}>Continue as Pharmacy →</Text>
        </Pressable>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: COLORS.background,
  },
  container: {
    flexGrow: 1,
    paddingHorizontal: 20,
    paddingTop: 24,
    paddingBottom: 32,
  },
  header: {
    marginBottom: 22,
  },
  title: {
    fontSize: 26,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 6,
  },
  subtitle: {
    fontSize: 15,
    lineHeight: 22,
    color: COLORS.textMuted,
  },
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 14,
    padding: 20,
    borderWidth: 1.5,
    borderColor: COLORS.primaryBorder,
    marginBottom: 16,
  },
  cardPressed: {
    backgroundColor: COLORS.primaryLight,
    borderColor: COLORS.primary,
  },
  pill: {
    alignSelf: 'flex-start',
    backgroundColor: COLORS.primaryLight,
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
    marginBottom: 10,
  },
  pillText: {
    color: COLORS.primary,
    fontSize: 11,
    fontWeight: '700',
    letterSpacing: 0.6,
  },
  cardTitle: {
    fontSize: 20,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 6,
  },
  cardDesc: {
    fontSize: 14,
    lineHeight: 21,
    color: COLORS.textMuted,
    marginBottom: 14,
  },
  cardAction: {
    fontSize: 14,
    fontWeight: '700',
    color: COLORS.primary,
  },
});
