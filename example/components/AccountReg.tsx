import React, { useState } from 'react';
import { Button, StyleSheet, Text, TextInput, View } from 'react-native';
import ExpoLinphoneModule, { SipTransport } from 'expo-linphone';

type AccountRegProps = {
  isInitialized: boolean;
  appendLog: (line: string) => void;
};

const AccountReg = ({ isInitialized, appendLog }: AccountRegProps) => {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [domain, setDomain] = useState('');
  const [authId, setAuthId] = useState('');
  const [port, setPort] = useState('5060');
  const [transport, setTransport] = useState<SipTransport>('UDP');

  const handleRegister = async () => {
    const trimmedPort = port.trim();
    const parsedPort = trimmedPort ? Number(trimmedPort) : undefined;
    if (
      parsedPort !== undefined &&
      (!Number.isInteger(parsedPort) || parsedPort < 1 || parsedPort > 65535)
    ) {
      appendLog('Register Error: Port must be a number between 1 and 65535.');
      return;
    }

    try {
      await ExpoLinphoneModule.register({
        username: username.trim(),
        password,
        domain: domain.trim(),
        transport,
        port: parsedPort,
        authId: authId.trim() || undefined,
      });
      appendLog(`Registering ${username.trim()}@${domain.trim()} (${transport})`);
    } catch (e: any) {
      appendLog(`Register Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  return (
    <>
      <Text style={styles.section}>1. SIP Account</Text>
      <TextInput
        style={styles.input}
        placeholder="Username / Extension (e.g. 1001)"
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
        placeholder="Domain / IP (e.g. sip.example.org)"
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
        placeholder="Port (optional, e.g. 5060)"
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
        <Button title="Register" disabled={!isInitialized} onPress={handleRegister} />
        <Button
          title="Unregister"
          color="#e67e22"
          disabled={!isInitialized}
          onPress={() => ExpoLinphoneModule.unregister()}
        />
        <Button
          title="Clear"
          color="#7f8c8d"
          disabled={!isInitialized}
          onPress={() => ExpoLinphoneModule.clearAccounts()}
        />
      </View>
    </>
  );
};

export default AccountReg;

const styles = StyleSheet.create({
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
  input: { borderWidth: 1, borderColor: '#ccc', borderRadius: 6, padding: 10 },
});
