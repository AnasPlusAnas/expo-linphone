import { Button, StyleSheet, Text, View } from 'react-native';
import React, { useEffect, useState } from 'react';
import ExpoLinphoneModule from 'expo-linphone';

type CoreInitProps = {
  regStatus: string;
  callStatus: string;
  setRegStatus: (status: string) => void;
  setCallStatus: (status: string) => void;
  refreshSnapshot: () => void;
};

const CoreInit = ({
  regStatus,
  callStatus,
  setRegStatus,
  setCallStatus,
  refreshSnapshot,
}: CoreInitProps) => {
  const [coreStatus, setCoreStatus] = useState('Not initialized');
  const [verifyServerCertificates, setVerifyServerCertificates] = useState(true);
  const [verifyServerCN, setVerifyServerCN] = useState(true);

  const handleInit = async () => {
    try {
      const info = await ExpoLinphoneModule.initialize({
        debug: true,
        notifications: {
          incomingTitle: 'Incoming BIG BOY Call',
          ongoingTitle: 'Office Line',
          ringtoneEnabled: true,
        },
        verifyServerCertificates,
        verifyServerCN,
      });
      setCoreStatus(`Initialized (v${info.version})`);
      refreshSnapshot();
    } catch (e: any) {
      setCoreStatus(`Init Error: ${e.message}`);
    }
  };

  useEffect(() => {
    if (!ExpoLinphoneModule.isInitialized()) return;

    const updateCerts = async () => {
      try {
        await ExpoLinphoneModule.setCertificateVerification(
          verifyServerCertificates,
          verifyServerCN
        );
        setCoreStatus('Certificate verification updated');
      } catch (e: any) {
        setCoreStatus(`Verify Error: ${e.message}`);
      }
    };

    updateCerts();
  }, [verifyServerCertificates, verifyServerCN]);

  return (
    <>
      <Text style={styles.title}>Expo Linphone</Text>
      <Text style={styles.badge}>Core: {coreStatus}</Text>
      <Text style={styles.badge}>Registration: {regStatus}</Text>
      <Text style={styles.badge}>Call: {callStatus}</Text>

      <View style={styles.row}>
        <Button title="Init Core" onPress={handleInit} />
        <Button
          title="Terminate"
          color="#c0392b"
          onPress={async () => {
            await ExpoLinphoneModule.terminate();
            setCoreStatus('Terminated');
            setRegStatus('None');
            setCallStatus('Idle');
            refreshSnapshot();
          }}
        />
      </View>

      <View style={styles.row}>
        <View style={styles.toggleRow}>
          <Text>Verify Server Certificates</Text>
          <Button
            title={verifyServerCertificates ? 'ON' : 'OFF'}
            color={verifyServerCertificates ? '#27ae60' : '#c0392b'}
            onPress={() => setVerifyServerCertificates((prev) => !prev)}
          />
        </View>
        <View style={styles.toggleRow}>
          <Text>Verify Server CN</Text>
          <Button
            title={verifyServerCN ? 'ON' : 'OFF'}
            color={verifyServerCN ? '#27ae60' : '#c0392b'}
            onPress={() => setVerifyServerCN((prev) => !prev)}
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
