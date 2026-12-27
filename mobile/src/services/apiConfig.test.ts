import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('react-native', () => ({
  Platform: { OS: 'android' },
}));

const originalDemoMode = process.env.EXPO_PUBLIC_DEMO_MODE;
const originalApiUrl = process.env.EXPO_PUBLIC_API_URL;

async function loadApiConfig(
  demoMode: string | undefined,
  apiUrl: string | undefined,
  isDevelopment: boolean
) {
  if (demoMode === undefined) {
    delete process.env.EXPO_PUBLIC_DEMO_MODE;
  } else {
    process.env.EXPO_PUBLIC_DEMO_MODE = demoMode;
  }

  if (apiUrl === undefined) {
    delete process.env.EXPO_PUBLIC_API_URL;
  } else {
    process.env.EXPO_PUBLIC_API_URL = apiUrl;
  }

  vi.stubGlobal('__DEV__', isDevelopment);
  vi.resetModules();
  return await import('./apiConfig');
}

afterEach(() => {
  if (originalDemoMode === undefined) {
    delete process.env.EXPO_PUBLIC_DEMO_MODE;
  } else {
    process.env.EXPO_PUBLIC_DEMO_MODE = originalDemoMode;
  }

  if (originalApiUrl === undefined) {
    delete process.env.EXPO_PUBLIC_API_URL;
  } else {
    process.env.EXPO_PUBLIC_API_URL = originalApiUrl;
  }

  vi.unstubAllGlobals();
  vi.resetModules();
});

describe('demo API configuration', () => {
  it('uses only the local API for an explicitly configured demo build', async () => {
    const config = await loadApiConfig(
      'true',
      'http://127.0.0.1:8080',
      false
    );

    expect(config.API_BASE_URL).toBe('http://127.0.0.1:8080');
  });

  it('rejects a missing or non-loopback API URL in demo mode', async () => {
    await expect(loadApiConfig('true', undefined, false)).rejects.toThrow(
      'The local demo build must explicitly target http://127.0.0.1:8080.'
    );
    await expect(
      loadApiConfig('true', 'https://example.invalid/api', false)
    ).rejects.toThrow(
      'The local demo build must explicitly target http://127.0.0.1:8080.'
    );
  });

  it('preserves the existing production fallback outside demo mode', async () => {
    const config = await loadApiConfig(undefined, undefined, false);

    expect(config.API_BASE_URL).toBe(
      'https://tdiynosmwyymepalvvdn.supabase.co/functions/v1/medfinder-api'
    );
  });
});
