import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.kptyagi.ludo',
  appName: 'Ludo with friendzzz',
  webDir: 'dist',
  android: {
    backgroundColor: '#5C341E',
    allowMixedContent: false,
  },
  server: {
    androidScheme: 'https',
  },
};

export default config;
