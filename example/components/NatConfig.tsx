import React, { useState } from 'react';
import { Button, StyleSheet, Text, TextInput, View } from 'react-native';
import ExpoLinphoneModule from 'expo-linphone';

type NatConfigProps = {
  isInitialized: boolean;
  appendLog: (line: string) => void;
};

const NatConfig = ({ isInitialized, appendLog }: NatConfigProps) => {
  const [iceEnabled, setIceEnabled] = useState(true);
  const [stunEnabled, setStunEnabled] = useState(true);
  const [turnEnabled, setTurnEnabled] = useState(false);
  const [forcedIceRelay, setForcedIceRelay] = useState(false);
  const [stunServer, setStunServer] = useState('stun.linphone.org');
  const [stunServerUsername, setStunServerUsername] = useState('');
  const [turnPassword, setTurnPassword] = useState('');

  const handleApply = async () => {
    try {
      const applied = await ExpoLinphoneModule.setNatPolicy({
        iceEnabled,
        stunEnabled,
        turnEnabled,
        forcedIceRelay,
        stunServer: stunServer.trim(),
        stunServerUsername: stunServerUsername.trim() || undefined,
        turnPassword: turnPassword || undefined,
        turnTransports: turnEnabled ? { udp: true, tcp: true, tls: false } : undefined,
      });
      appendLog(
        `NAT applied: ice=${applied.iceEnabled}, stun=${applied.stunEnabled}, turn=${applied.turnEnabled}, server=${applied.stunServer || '(none)'}`
      );
    } catch (e: any) {
      appendLog(`NAT Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  const handleClear = async () => {
    try {
      await ExpoLinphoneModule.clearNatPolicy();
      appendLog('NAT policy cleared');
    } catch (e: any) {
      appendLog(`NAT Clear Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  return (
    <>
      <Text style={styles.section}>1b. NAT Traversal (ICE / STUN / TURN)</Text>
      <TextInput
        style={styles.input}
        placeholder="STUN/TURN server (e.g. stun.linphone.org or turn.example.com:3478)"
        autoCapitalize="none"
        value={stunServer}
        onChangeText={setStunServer}
      />
      <TextInput
        style={styles.input}
        placeholder="TURN username (optional)"
        autoCapitalize="none"
        value={stunServerUsername}
        onChangeText={setStunServerUsername}
      />
      <TextInput
        style={styles.input}
        placeholder="TURN password (optional)"
        secureTextEntry
        value={turnPassword}
        onChangeText={setTurnPassword}
      />

      <View style={styles.row}>
        <Button
          title={`ICE: ${iceEnabled ? 'ON' : 'OFF'}`}
          color={iceEnabled ? '#27ae60' : '#7f8c8d'}
          onPress={() => setIceEnabled((v) => !v)}
        />
        <Button
          title={`STUN: ${stunEnabled ? 'ON' : 'OFF'}`}
          color={stunEnabled ? '#27ae60' : '#7f8c8d'}
          onPress={() => setStunEnabled((v) => !v)}
        />
        <Button
          title={`TURN: ${turnEnabled ? 'ON' : 'OFF'}`}
          color={turnEnabled ? '#27ae60' : '#7f8c8d'}
          onPress={() => setTurnEnabled((v) => !v)}
        />
        <Button
          title={`Force Relay: ${forcedIceRelay ? 'ON' : 'OFF'}`}
          color={forcedIceRelay ? '#e67e22' : '#7f8c8d'}
          onPress={() => setForcedIceRelay((v) => !v)}
        />
      </View>

      <View style={styles.row}>
        <Button title="Apply NAT Policy" disabled={!isInitialized} onPress={handleApply} />
        <Button title="Clear NAT" color="#7f8c8d" disabled={!isInitialized} onPress={handleClear} />
      </View>
    </>
  );
};

export default NatConfig;

const styles = StyleSheet.create({
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
  input: { borderWidth: 1, borderColor: '#ccc', borderRadius: 6, padding: 10 },
});
