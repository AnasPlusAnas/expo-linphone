import { StyleSheet, Text, View } from 'react-native';
import ExpoLinphoneModule from 'expo-linphone';

export default function App() {
  let version = 'Loading...';
  try {
    version = ExpoLinphoneModule.getCoreVersion();
  } catch (e: any) {
    version = `Error: ${e.message}`;
  }

  return (
    <View style={styles.container}>
      <Text style={styles.title}>Linphone Core Version</Text>
      <Text style={styles.version}>{version}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, alignItems: 'center', justifyContent: 'center', padding: 20 },
  title: { fontSize: 18, fontWeight: '600', marginBottom: 8 },
  version: { fontSize: 16, color: '#333' },
});
