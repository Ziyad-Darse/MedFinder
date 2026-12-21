import React from 'react';
import { ActivityIndicator, Alert, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../auth/AuthContext';
import { PrimaryButton } from '../components/PrimaryButton';
import { COLORS } from '../theme/colors';
import { RootStackParamList } from '../types/navigation';

type Props = NativeStackScreenProps<RootStackParamList, 'Welcome'>;

export function WelcomeScreen({ navigation }: Props) {
  const { isAuthenticated, isRestoring, user, role, signOut } = useAuth();

  return (
    <SafeAreaView style={styles.safeArea}>
      <View style={styles.container}>
        <View style={styles.badge}>
          <Text style={styles.badgeText}>MedFinder Mobile</Text>
        </View>

        <Text style={styles.title}>Find Medicines Fast</Text>
        <Text style={styles.subtitle}>
          Search medicine availability across local pharmacies, compare prices,
          and reserve what you need in seconds.
        </Text>

        {isRestoring ? (
          <View style={styles.card}>
            <ActivityIndicator color={COLORS.primary} />
          </View>
        ) : isAuthenticated && user ? (
          <View style={styles.card}>
            <Text style={styles.cardTitle}>Signed In</Text>
            <Text style={styles.cardItem}>Username: {user.username}</Text>
            <Text style={styles.cardItem}>Email: {user.email}</Text>
            <Text style={styles.cardItem}>Role: {role}</Text>
          </View>
        ) : (
          <View style={styles.card}>
            <Text style={styles.cardTitle}>Available Roles</Text>
            <Text style={styles.cardItem}>
              • Customers: Search, compare prices, and reserve medicines
            </Text>
            <Text style={styles.cardItem}>
              • Pharmacies: Manage stock, prices, and reservation requests
            </Text>
          </View>
        )}

        <View style={styles.actions}>
          {isAuthenticated ? (
            <>
              <PrimaryButton
                title="Search Medicines"
                onPress={() =>
                  Alert.alert(
                    'MedFinder',
                    'Customer & Pharmacy dashboards will be added in the next step.'
                  )
                }
              />
              <PrimaryButton
                title="Sign Out"
                variant="secondary"
                onPress={() => {
                  void signOut();
                }}
              />
            </>
          ) : (
            <>
              <PrimaryButton
                title="Sign In / Register"
                onPress={() => navigation.navigate('AccountSelect')}
              />
              <PrimaryButton
                title="Browse as Customer"
                variant="secondary"
                onPress={() => navigation.navigate('CustomerLogin')}
              />
            </>
          )}
        </View>
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: COLORS.background,
  },
  container: {
    flex: 1,
    paddingHorizontal: 24,
    justifyContent: 'center',
  },
  badge: {
    alignSelf: 'flex-start',
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 999,
    marginBottom: 16,
  },
  badgeText: {
    color: COLORS.primary,
    fontSize: 13,
    fontWeight: '700',
  },
  title: {
    fontSize: 30,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 10,
  },
  subtitle: {
    fontSize: 16,
    lineHeight: 24,
    color: COLORS.textMuted,
    marginBottom: 24,
  },
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 12,
    padding: 16,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    marginBottom: 28,
    gap: 8,
  },
  cardTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 4,
  },
  cardItem: {
    fontSize: 14,
    lineHeight: 20,
    color: COLORS.textMuted,
  },
  actions: {
    gap: 12,
  },
});
