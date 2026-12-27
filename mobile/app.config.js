const DEMO_API_URL = 'http://127.0.0.1:8080';
const { withAndroidManifest } = require('@expo/config-plugins');

module.exports = ({ config }) => {
  if (process.env.EXPO_PUBLIC_DEMO_MODE !== 'true') {
    return config;
  }

  if (process.env.EXPO_PUBLIC_API_URL?.trim() !== DEMO_API_URL) {
    throw new Error(
      'The local demo build must explicitly target http://127.0.0.1:8080.'
    );
  }

  const demoConfig = {
    ...config,
    name: 'MedFinder Demo',
    android: {
      ...config.android,
      package: 'com.medfinder.mobile.demo',
    },
  };

  return withAndroidManifest(demoConfig, (modConfig) => {
    const application = modConfig.modResults.manifest.application?.[0];
    if (!application) {
      throw new Error('The demo Android manifest has no application element.');
    }
    application.$['android:usesCleartextTraffic'] = 'true';
    return modConfig;
  });
};
