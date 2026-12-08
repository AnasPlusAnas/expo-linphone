import React, { useState } from 'react';
import { Button, StyleSheet, Text, View } from 'react-native';
import ExpoLinphoneModule, { RegistrationState } from 'expo-linphone';

type CoreInitProps = {
  isInitialized: boolean;
  setIsInitialized: (initialized: boolean) => void;
  regStatus: RegistrationState;
  callStatus: string;
  refreshSnapshot: () => Promise<void>;
  appendLog: (line: string) => void;
};

const CoreInit = ({
  isInitialized,
  setIsInitialized,
  regStatus,
  callStatus,
  refreshSnapshot,
  appendLog,
}: CoreInitProps) => {
  const [coreStatus, setCoreStatus] = useState('Not initialized');
  const [verifyServerCertificates, setVerifyServerCertificates] = useState(true);
  const [verifyServerCN, setVerifyServerCN] = useState(true);

  const handleInit = async () => {
    try {
      const info = await ExpoLinphoneModule.initialize({
        debug: true,
        notifications: {
          incomingTitle: 'Incoming SIP Call',
          ongoingTitle: 'SIP Voice Call',
          ringtoneEnabled: true,
        },
        verifyServerCertificates,
        verifyServerCN,
      });
      setIsInitialized(true);
      setCoreStatus(`Initialized (v${info.version})`);
      appendLog(`Core initialized (v${info.version}, alreadyInitialized=${info.alreadyInitialized})`);
      await refreshSnapshot();
    } catch (e: any) {
      setCoreStatus(`Init Error: ${e.message}`);
      appendLog(`Init Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  const handleToggleCerts = async (nextVerifyCerts: boolean, nextVerifyCN: boolean) => {
    setVerifyServerCertificates(nextVerifyCerts);
    setVerifyServerCN(nextVerifyCN);
    if (!ExpoLinphoneModule.isInitialized()) return;

    try {
      await ExpoLinphoneModule.setCertificateVerification(nextVerifyCerts, nextVerifyCN);
      appendLog(`TLS verification updated (certs=${nextVerifyCerts}, cn=${nextVerifyCN})`);
    } catch (e: any) {
      appendLog(`TLS Update Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  return (
    <>
      <Text style={styles.title}>Expo Linphone Example</Text>
      <Text style={styles.badge}>Core: {coreStatus}</Text>
      <Text style={styles.badge}>Registration: {regStatus}</Text>
      <Text style={styles.badge}>Call: {callStatus}</Text>

      <View style={styles.row}>
        <Button title="Init Core" onPress={handleInit} disabled={isInitialized} />
        <Button
          title="Terminate"
          color="#c0392b"
          disabled={!isInitialized}
          onPress={async () => {
            await ExpoLinphoneModule.terminate();
            setIsInitialized(false);
            setCoreStatus('Terminated');
            appendLog('Core terminated');
            await refreshSnapshot();
          }}
        />
      </View>

      <View style={styles.row}>
        <View style={styles.toggleRow}>
          <Text>Verify Certs</Text>
          <Button
            title={verifyServerCertificates ? 'ON' : 'OFF'}
            color={verifyServerCertificates ? '#27ae60' : '#c0392b'}
            onPress={() => handleToggleCerts(!verifyServerCertificates, verifyServerCN)}
          />
        </View>
        <View style={styles.toggleRow}>
          <Text>Verify CN</Text>
          <Button
            title={verifyServerCN ? 'ON' : 'OFF'}
            color={verifyServerCN ? '#27ae60' : '#c0392b'}
            onPress={() => handleToggleCerts(verifyServerCertificates, !verifyServerCN)}
          />
        </View>
      </View>
    </>
  );
};

export default CoreInit;

const styles = StyleSheet.create({
  title: { fontSize: 20, fontWeight: '700' },
  badge: { fontSize: 13, fontWeight: '600', color: '#222' },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
  toggleRow: { flexDirection: 'row', alignItems: 'center', gap: 8 },
});
