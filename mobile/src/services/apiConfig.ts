import { Platform } from 'react-native';

const PRODUCTION_API_URL =
  'https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api';
const LOCAL_DEV_API_URL =
  Platform.OS === 'android' ? 'http://10.0.2.2:8080' : 'http://127.0.0.1:8080';

/**
 * MedFinder Java REST API base URL.
 * - Uses EXPO_PUBLIC_API_URL when explicitly set (e.g., EAS preview/production builds or USB dev).
 * - In production bundles (__DEV__ === false), defaults to the public HTTPS Supabase Edge Function.
 * - In local development (__DEV__ === true), falls back to 10.0.2.2:8080 (Android) or 127.0.0.1:8080.
 */
export const API_BASE_URL: string = (
  process.env.EXPO_PUBLIC_API_URL?.trim() ||
  (__DEV__ ? LOCAL_DEV_API_URL : PRODUCTION_API_URL)
).replace(/\/+$/, '');
