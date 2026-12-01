const { getDefaultConfig } = require('expo/metro-config');
const path = require('path');

const projectRoot = __dirname;
const workspaceRoot = path.resolve(projectRoot, '..');

const config = getDefaultConfig(projectRoot);

// Watch the root module's src folder, NOT the entire root folder (which has duplicate node_modules)
config.watchFolders = [path.resolve(workspaceRoot, 'src')];

// Force Metro to resolve all dependencies (react, react-native, expo) strictly from example/node_modules
config.resolver.disableHierarchicalLookup = true;
config.resolver.nodeModulesPaths = [path.resolve(projectRoot, 'node_modules')];
config.resolver.extraNodeModules = {
  'expo-linphone': path.resolve(workspaceRoot, 'src'),
};

module.exports = config;
