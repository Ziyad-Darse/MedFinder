import React from 'react';
import {
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { PrimaryButton } from '../../components/PrimaryButton';
import { COLORS } from '../../theme/colors';
import { CustomerStackParamList } from '../../types/navigation';

type Props = NativeStackScreenProps<CustomerStackParamList, 'CustomerDashboard'>;

const EXAMPLE_CATEGORIES = [
  { label: 'Painkiller', code: 'PK' },
  { label: 'Antibiotic', code: 'AB' },
  { label: 'Vitamin', code: 'VT' },
  { label: 'Antihistamine', code: 'AH' },
  { label: 'Other', code: 'OT' },
] as const;

export function CustomerDashboardScreen({ navigation }: Props) {
  const { user, signOut } = useAuth();

  return (
    <SafeAreaView style={styles.safeArea}>
      <ScrollView
        contentContainerStyle={styles.container}
        showsVerticalScrollIndicator={false}
      >
        {/* Header */}
        <View style={styles.headerRow}>
          <View style={styles.headerTextWrap}>
            <Text style={styles.greeting}>
              Welcome, {user?.username ?? 'Customer'}
            </Text>
            <Text style={styles.subtitle}>
              Find medicines from nearby pharmacies.
            </Text>
          </View>
          <Pressable
            onPress={() => navigation.navigate('CustomerProfile')}
            style={({ pressed }) => [
              styles.profileButton,
              pressed && styles.pressed,
            ]}
            accessibilityRole="button"
            accessibilityLabel="Open customer profile"
          >
            <Text style={styles.profileInitial}>
              {(user?.username?.[0] ?? 'C').toUpperCase()}
            </Text>
          </Pressable>
        </View>

        {/* Prominent Search Entry */}
        <Pressable
          onPress={() => navigation.navigate('MedicineSearch')}
          style={({ pressed }) => [
            styles.searchBox,
            pressed && styles.searchBoxPressed,
          ]}
          accessibilityRole="button"
          accessibilityLabel="Search medicines by name"
        >
          <Text style={styles.searchIcon}>🔍</Text>
          <Text style={styles.searchPlaceholder}>
            Search medicines by name...
          </Text>
        </Pressable>

        {/* Example Categories */}
        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Browse Categories</Text>
          <View style={styles.categoryGrid}>
            {EXAMPLE_CATEGORIES.map((item) => (
              <Pressable
                key={item.label}
                onPress={() =>
                  navigation.navigate('MedicineSearch', { category: item.label })
                }
                style={({ pressed }) => [
                  styles.categoryCard,
                  pressed && styles.categoryCardPressed,
                ]}
              >
                <View style={styles.categoryBadge}>
                  <Text style={styles.categoryBadgeText}>{item.code}</Text>
                </View>
                <Text style={styles.categoryLabel}>{item.label}</Text>
              </Pressable>
            ))}
          </View>
        </View>

        {/* Reservations */}
        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Reservations</Text>
          <Pressable
            onPress={() => navigation.navigate('CustomerReservations')}
            style={({ pressed }) => [
              styles.actionCard,
              pressed && styles.categoryCardPressed,
            ]}
          >
            <View style={styles.actionTextWrap}>
              <Text style={styles.actionTitle}>My Reservations</Text>
              <Text style={styles.actionDesc}>
                View your pending, approved, and past medicine reservations.
              </Text>
            </View>
            <Text style={styles.actionArrow}>→</Text>
          </Pressable>
        </View>

        {/* Account */}
        <View style={styles.accountCard}>
          <Text style={styles.sectionTitle}>Account</Text>
          {user ? (
            <View style={styles.accountInfo}>
              <Text style={styles.accountLine}>Username: {user.username}</Text>
              <Text style={styles.accountLine}>Email: {user.email}</Text>
              <Text style={styles.accountLine}>Role: {user.role}</Text>
            </View>
          ) : null}
          <PrimaryButton
            title="Sign Out"
            variant="secondary"
            onPress={() => {
              Alert.alert(
                'Sign Out',
                'Are you sure you want to sign out of your MedFinder account?',
                [
                  { text: 'Cancel', style: 'cancel' },
                  {
                    text: 'Sign Out',
                    style: 'destructive',
                    onPress: () => {
                      void signOut();
                    },
                  },
                ]
              );
            }}
          />
        </View>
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
    paddingTop: 18,
    paddingBottom: 28,
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 20,
    gap: 12,
  },
  headerTextWrap: {
    flex: 1,
  },
  greeting: {
    fontSize: 24,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 4,
  },
  subtitle: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
  profileButton: {
    width: 44,
    height: 44,
    borderRadius: 22,
    backgroundColor: COLORS.primary,
    alignItems: 'center',
    justifyContent: 'center',
  },
  profileInitial: {
    color: COLORS.white,
    fontSize: 18,
    fontWeight: '700',
  },
  pressed: {
    opacity: 0.85,
  },
  searchBox: {
    flexDirection: 'row',
    alignItems: 'center',
    backgroundColor: COLORS.surface,
    borderWidth: 1.5,
    borderColor: COLORS.primaryBorder,
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 14,
    marginBottom: 24,
    gap: 10,
  },
  searchBoxPressed: {
    backgroundColor: COLORS.primaryLight,
    borderColor: COLORS.primary,
  },
  searchIcon: {
    fontSize: 16,
  },
  searchPlaceholder: {
    fontSize: 15,
    color: COLORS.textMuted,
  },
  section: {
    marginBottom: 22,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 12,
  },
  categoryGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 10,
  },
  categoryCard: {
    width: '48%',
    backgroundColor: COLORS.surface,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    borderRadius: 12,
    padding: 14,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  categoryCardPressed: {
    backgroundColor: COLORS.primaryLight,
    borderColor: COLORS.primary,
  },
  categoryBadge: {
    width: 34,
    height: 34,
    borderRadius: 8,
    backgroundColor: COLORS.primaryLight,
    alignItems: 'center',
    justifyContent: 'center',
  },
  categoryBadgeText: {
    color: COLORS.primary,
    fontSize: 12,
    fontWeight: '700',
  },
  categoryLabel: {
    flex: 1,
    fontSize: 14,
    fontWeight: '600',
    color: COLORS.text,
  },
  actionCard: {
    backgroundColor: COLORS.surface,
    borderWidth: 1.5,
    borderColor: COLORS.primaryBorder,
    borderRadius: 12,
    padding: 16,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
  },
  actionTextWrap: {
    flex: 1,
  },
  actionTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 4,
  },
  actionDesc: {
    fontSize: 13,
    lineHeight: 19,
    color: COLORS.textMuted,
  },
  actionArrow: {
    fontSize: 20,
    fontWeight: '700',
    color: COLORS.primary,
  },
  accountCard: {
    backgroundColor: COLORS.surface,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    borderRadius: 12,
    padding: 16,
  },
  accountInfo: {
    marginBottom: 14,
    gap: 4,
  },
  accountLine: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
});
