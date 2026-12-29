import { Platform } from 'react-native';
import * as SecureStore from 'expo-secure-store';
import { UserDto } from '../types/api';

const SESSION_KEY = 'medfinder_auth_session';

export interface StoredSession {
  token: string;
  user: UserDto;
  expiresAtEpochMs: number;
}

export async function saveSession(session: StoredSession): Promise<void> {
  if (Platform.OS === 'web') {
    return;
  }
  await SecureStore.setItemAsync(SESSION_KEY, JSON.stringify(session));
}

export interface LoadSessionResult {
  session: StoredSession | null;
  expired: boolean;
}

export async function loadSessionWithStatus(): Promise<LoadSessionResult> {
  if (Platform.OS === 'web') {
    return { session: null, expired: false };
  }
  try {
    const raw = await SecureStore.getItemAsync(SESSION_KEY);
    if (!raw) {
      return { session: null, expired: false };
    }
    const parsed = JSON.parse(raw) as Partial<StoredSession>;
    if (
      !parsed.token ||
      !parsed.user ||
      typeof parsed.expiresAtEpochMs !== 'number'
    ) {
      await clearSession();
      return { session: null, expired: false };
    }
    if (Date.now() >= parsed.expiresAtEpochMs) {
      await clearSession();
      return { session: null, expired: true };
    }
    return { session: parsed as StoredSession, expired: false };
  } catch {
    await clearSession();
    return { session: null, expired: false };
  }
}

export async function loadSession(): Promise<StoredSession | null> {
  const { session } = await loadSessionWithStatus();
  return session;
}

export async function clearSession(): Promise<void> {
  if (Platform.OS === 'web') {
    return;
  }
  await SecureStore.deleteItemAsync(SESSION_KEY);
}
