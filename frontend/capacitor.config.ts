import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.kaly.app',
  appName: 'Kaly',
  webDir: 'dist/kaly/browser',
  server: {
    androidScheme: 'https'
  }
};

export default config;
