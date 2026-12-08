// Reexport the native module. On web, it will be resolved to ExpoLinphoneModule.web.ts
// and on native platforms to ExpoLinphoneModule.ts
export { default } from './ExpoLinphoneModule';
export * from './ExpoLinphone.types';
export * from './hooks';
