import React, { useCallback, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useFocusEffect } from '@react-navigation/native';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { pharmacyReservationService } from '../../services/pharmacyReservationService';
import { COLORS } from '../../theme/colors';
import { PharmacyStackParamList } from '../../types/navigation';

type Props = NativeStackScreenProps<PharmacyStackParamList, 'PharmacyDashboard'>;

export function PharmacyDashboardScreen({ navigation }: Props) {
  const { user, token, signOut } = useAuth();
  const [pendingCount, setPendingCount] = useState<number | null>(null);
  const [isLoadingCount, setIsLoadingCount] = useState(false);

  const fetchPendingCount = useCallback(async () => {
    if (!token) {
      return;
    }
    setIsLoadingCount(true);
    try {
      const pending = await pharmacyReservationService.listReservations(
        token,
        'PENDING'
      );
      setPendingCount(pending.length);
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        void signOut();
        return;
      }
      setPendingCount(null);
    } finally {
      setIsLoadingCount(false);
    }
  }, [token, signOut]);

  useFocusEffect(
    useCallback(() => {
      void fetchPendingCount();
    }, [fetchPendingCount])
  );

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
              Welcome, {user?.username ?? 'Pharmacy'}
            </Text>
            <Text style={styles.subtitle}>
              Manage incoming reservations and view your medicine stock.
            </Text>
          </View>
          <Pressable
            onPress={() => navigation.navigate('PharmacyProfile')}
            style={({ pressed }) => [
              styles.profileButton,
              pressed && styles.pressed,
            ]}
            accessibilityRole="button"
            accessibilityLabel="Open pharmacy profile"
          >
            <Text style={styles.profileInitial}>
              {(user?.username?.[0] ?? 'P').toUpperCase()}
            </Text>
          </Pressable>
        </View>

        {/* Pending Reservations Summary Card */}
        <Pressable
          onPress={() =>
            navigation.navigate('PharmacyReservations', {
              initialStatus: 'PENDING',
            })
          }
          style={({ pressed }) => [
            styles.highlightCard,
            pressed && styles.cardPressed,
          ]}
        >
          <View style={styles.highlightTextWrap}>
            <Text style={styles.highlightLabel}>Pending Requests</Text>
            <Text style={styles.highlightTitle}>Incoming Reservations</Text>
            <Text style={styles.highlightDesc}>
              Review, approve, or reject pending customer requests.
            </Text>
          </View>
          <View style={styles.countBadge}>
            {isLoadingCount ? (
              <ActivityIndicator size="small" color={COLORS.primary} />
            ) : (
              <Text style={styles.countValue}>
                {pendingCount !== null ? String(pendingCount) : '—'}
              </Text>
            )}
          </View>
        </Pressable>

        {/* Action Cards */}
        <View style={styles.section}>
          <Text style={styles.sectionTitle}>Pharmacy Operations</Text>

          <Pressable
            onPress={() => navigation.navigate('PharmacyReservations')}
            style={({ pressed }) => [
              styles.actionCard,
              pressed && styles.cardPressed,
            ]}
          >
            <View style={styles.actionTextWrap}>
              <Text style={styles.actionTitle}>All Reservations</Text>
              <Text style={styles.actionDesc}>
                Filter by pending, approved, rejected, or cancelled status.
              </Text>
            </View>
            <Text style={styles.actionArrow}>→</Text>
          </Pressable>

          <Pressable
            onPress={() => navigation.navigate('PharmacyInventory')}
            style={({ pressed }) => [
              styles.actionCard,
              pressed && styles.cardPressed,
            ]}
          >
            <View style={styles.actionTextWrap}>
              <Text style={styles.actionTitle}>Inventory Overview</Text>
              <Text style={styles.actionDesc}>
                View medicines stocked by your pharmacy, prices, and quantities.
              </Text>
            </View>
            <Text style={styles.actionArrow}>→</Text>
          </Pressable>
        </View>

        {/* Account */}
        <View style={styles.accountCard}>
          <Text style={styles.sectionTitle}>Pharmacy Account</Text>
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
                'Are you sure you want to sign out of your MedFinder pharmacy account?',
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
  highlightCard: {
    backgroundColor: COLORS.primary,
    borderRadius: 14,
    padding: 18,
    marginBottom: 22,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 14,
  },
  highlightTextWrap: {
    flex: 1,
  },
  highlightLabel: {
    fontSize: 12,
    fontWeight: '700',
    color: '#DBEAFE',
    textTransform: 'uppercase',
    marginBottom: 4,
  },
  highlightTitle: {
    fontSize: 19,
    fontWeight: '700',
    color: COLORS.white,
    marginBottom: 4,
  },
  highlightDesc: {
    fontSize: 13,
    lineHeight: 19,
    color: '#EFF6FF',
  },
  countBadge: {
    minWidth: 54,
    height: 54,
    borderRadius: 12,
    backgroundColor: COLORS.white,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 10,
  },
  countValue: {
    fontSize: 22,
    fontWeight: '700',
    color: COLORS.primary,
  },
  section: {
    marginBottom: 22,
    gap: 12,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '700',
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
  cardPressed: {
    opacity: 0.9,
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
    gap: 10,
  },
  accountInfo: {
    gap: 4,
  },
  accountLine: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
});
