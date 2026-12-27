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

export async function loadSession(): Promise<StoredSession | null> {
  if (Platform.OS === 'web') {
    return null;
  }
  try {
    const raw = await SecureStore.getItemAsync(SESSION_KEY);
    if (!raw) {
      return null;
    }
    const parsed = JSON.parse(raw) as Partial<StoredSession>;
    if (
      !parsed.token ||
      !parsed.user ||
      typeof parsed.expiresAtEpochMs !== 'number' ||
      Date.now() >= parsed.expiresAtEpochMs
    ) {
      await clearSession();
      return null;
    }
    return parsed as StoredSession;
  } catch {
    await clearSession();
    return null;
  }
}

export async function clearSession(): Promise<void> {
  if (Platform.OS === 'web') {
    return;
  }
  await SecureStore.deleteItemAsync(SESSION_KEY);
}
