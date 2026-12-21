import { Platform } from 'react-native';

/**
 * MedFinder Java REST API base URL.
 * - Android emulator connects to host machine via 10.0.2.2:8080.
 * - Physical Android devices on the same Wi-Fi must set EXPO_PUBLIC_API_URL
 *   (e.g. http://192.168.1.50:8080) in mobile/.env.
 */
export const API_BASE_URL: string = (
  process.env.EXPO_PUBLIC_API_URL?.trim() ||
  (Platform.OS === 'android' ? 'http://10.0.2.2:8080' : 'http://127.0.0.1:8080')
).replace(/\/+$/, '');
