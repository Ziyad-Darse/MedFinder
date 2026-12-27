import React, { useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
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
import { PharmacyStackParamList } from '../../types/navigation';

type Props = NativeStackScreenProps<PharmacyStackParamList, 'PharmacyProfile'>;

export function PharmacyProfileScreen({ navigation }: Props) {
  const { user, isRestoring, signOut } = useAuth();
  const [isSigningOut, setIsSigningOut] = useState(false);
  const signingOutRef = useRef(false);

  const executeSignOut = async () => {
    if (signingOutRef.current || isSigningOut) {
      return;
    }
    signingOutRef.current = true;
    setIsSigningOut(true);
    try {
      await signOut();
    } finally {
      signingOutRef.current = false;
      setIsSigningOut(false);
    }
  };

  const confirmSignOut = () => {
    if (signingOutRef.current || isSigningOut) {
      return;
    }
    Alert.alert(
      'Sign Out',
      'Are you sure you want to sign out of your MedFinder pharmacy account?',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Sign Out',
          style: 'destructive',
          onPress: () => {
            void executeSignOut();
          },
        },
      ]
    );
  };

  if (isRestoring) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['bottom']}>
        <View style={styles.centerState}>
          <ActivityIndicator size="large" color={COLORS.primary} />
          <Text style={styles.stateText}>Loading pharmacy profile...</Text>
        </View>
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <ScrollView
        contentContainerStyle={styles.container}
        showsVerticalScrollIndicator={false}
      >
        <View style={styles.headerCard}>
          <View style={styles.avatar}>
            <Text style={styles.avatarText}>
              {(user?.username?.[0] ?? 'P').toUpperCase()}
            </Text>
          </View>
          <Text style={styles.username}>
            {user?.username?.trim() ? user.username : 'Unavailable'}
          </Text>
          <View style={styles.rolePill}>
            <Text style={styles.rolePillText}>
              {user?.role ?? 'Unavailable'}
            </Text>
          </View>
        </View>

        <View style={styles.card}>
          <Text style={styles.sectionTitle}>Pharmacy Account Details</Text>
          <ProfileRow
            label="Account ID"
            value={user?.userId ? `#${user.userId}` : 'Unavailable'}
          />
          <ProfileRow
            label="Username"
            value={user?.username?.trim() ? user.username : 'Unavailable'}
          />
          <ProfileRow
            label="Login Email"
            value={user?.email?.trim() ? user.email : 'Unavailable'}
          />
          <ProfileRow label="Account Role" value={user?.role ?? 'Unavailable'} />
        </View>

        <View style={styles.infoNote}>
          <Text style={styles.infoNoteText}>
            Pharmacy name, address, phone number, and opening hours are stored
            on the server during registration and are not returned by the login
            endpoint.
          </Text>
        </View>

        <View style={styles.actions}>
          <PrimaryButton
            title="Back to Dashboard"
            onPress={() => navigation.navigate('PharmacyDashboard')}
            disabled={isSigningOut}
          />
          <PrimaryButton
            title="Sign Out"
            variant="secondary"
            onPress={confirmSignOut}
            loading={isSigningOut}
            disabled={isSigningOut}
          />
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

function ProfileRow({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.row}>
      <Text style={styles.rowLabel}>{label}</Text>
      <Text style={styles.rowValue}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: COLORS.background,
  },
  centerState: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 10,
  },
  stateText: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
  container: {
    flexGrow: 1,
    padding: 20,
  },
  headerCard: {
    backgroundColor: COLORS.surface,
    borderRadius: 14,
    padding: 20,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    alignItems: 'center',
    marginBottom: 16,
  },
  avatar: {
    width: 64,
    height: 64,
    borderRadius: 32,
    backgroundColor: COLORS.primary,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 12,
  },
  avatarText: {
    color: COLORS.white,
    fontSize: 26,
    fontWeight: '700',
  },
  username: {
    fontSize: 20,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 8,
  },
  rolePill: {
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    paddingHorizontal: 12,
    paddingVertical: 4,
    borderRadius: 999,
  },
  rolePillText: {
    color: COLORS.primary,
    fontSize: 12,
    fontWeight: '700',
  },
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 14,
    padding: 18,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    marginBottom: 14,
    gap: 12,
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 2,
  },
  row: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: 12,
  },
  rowLabel: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
  rowValue: {
    fontSize: 14,
    fontWeight: '600',
    color: COLORS.text,
  },
  infoNote: {
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    padding: 12,
    marginBottom: 20,
  },
  infoNoteText: {
    fontSize: 13,
    lineHeight: 19,
    color: COLORS.primaryDark,
  },
  actions: {
    gap: 12,
  },
});
