import { Button, StyleSheet, Text, TextInput, View } from 'react-native'
import React, { useState } from 'react'
import ExpoLinphoneModule from 'expo-linphone/ExpoLinphoneModule';
import { SipTransport } from 'expo-linphone';

const AccountReg = (
  { setRegStatus }: { setRegStatus: (status: string) => void }
) => {
  const [username, setUsername] = useState('6038');
  const [password, setPassword] = useState('6038');
  const [domain, setDomain] = useState('172.30.103.50');
  const [authId, setAuthId] = useState('');
  const [port, setPort] = useState('5060');
  const [transport, setTransport] = useState<SipTransport>('UDP');

  const handleRegister = async () => {
    try {
      await ExpoLinphoneModule.register({
        username: username.trim(),
        password,
        domain: domain.trim(),
        transport,
        port: port ? Number(port) : undefined,
        authId: authId.trim() || undefined,
      });
    } catch (e: any) {
      setRegStatus(`Register Error: ${e.message}`);
    }
  };

  return (
    <>
      <Text style={styles.section}>1. SIP Account</Text>
      <TextInput
        style={styles.input}
        placeholder="Username / Extension (e.g. 6038)"
        autoCapitalize="none"
        value={username}
        onChangeText={setUsername}
      />
      <TextInput
        style={styles.input}
        placeholder="Password"
        secureTextEntry
        value={password}
        onChangeText={setPassword}
      />
      <TextInput
        style={styles.input}
        placeholder="Domain / IP (e.g. 172.30.103.50)"
        autoCapitalize="none"
        value={domain}
        onChangeText={setDomain}
      />
      <TextInput
        style={styles.input}
        placeholder="Auth ID (optional)"
        autoCapitalize="none"
        value={authId}
        onChangeText={setAuthId}
      />
      <TextInput
        style={styles.input}
        placeholder="Port (optional)"
        keyboardType="numeric"
        value={port}
        onChangeText={setPort}
      />

      <View style={styles.row}>
        {(['UDP', 'TCP', 'TLS'] as SipTransport[]).map((t) => (
          <Button
            key={t}
            title={transport === t ? `[${t}]` : t}
            onPress={() => setTransport(t)}
          />
        ))}
      </View>

      <View style={styles.row}>
        <Button title="Register" onPress={handleRegister} />
        <Button title="Unregister" color="#e67e22" onPress={() => ExpoLinphoneModule.unregister()} />
        <Button title="Clear" color="#7f8c8d" onPress={() => ExpoLinphoneModule.clearAccounts()} />
      </View>
    </>
  )
}

export default AccountReg


const styles = StyleSheet.create({
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
  input: { borderWidth: 1, borderColor: '#ccc', borderRadius: 6, padding: 10 },
});


