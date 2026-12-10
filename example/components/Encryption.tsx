import React, { useEffect, useState } from 'react';
import { Button, StyleSheet, Text, View } from 'react-native';
import ExpoLinphoneModule, { CallEncryptionChangedEvent, MediaEncryption } from 'expo-linphone';

type EncryptionProps = {
  isInitialized: boolean;
  appendLog: (line: string) => void;
};

const ENCRYPTION_OPTIONS: MediaEncryption[] = ['None', 'SRTP', 'ZRTP', 'DTLS'];

const Encryption = ({ isInitialized, appendLog }: EncryptionProps) => {
  const [selected, setSelected] = useState<MediaEncryption>('SRTP');
  const [mandatory, setMandatory] = useState(false);
  const [current, setCurrent] = useState<MediaEncryption | null>(null);
  const [sas, setSas] = useState<CallEncryptionChangedEvent | null>(null);

  const refreshCurrent = async () => {
    try {
      const info = await ExpoLinphoneModule.getMediaEncryption();
      setCurrent(info.encryption);
      setMandatory(info.mandatory);
    } catch (e: any) {
      appendLog(`Encryption Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  useEffect(() => {
    if (!isInitialized) return;
    refreshCurrent().catch(() => {});
    const sub = ExpoLinphoneModule.addListener('onCallEncryptionChanged', (event) => {
      setSas(event.encrypted ? event : null);
      appendLog(
        `Encryption [${event.callId}]: encrypted=${event.encrypted}` +
          (event.authenticationToken ? `, SAS=${event.authenticationToken}` : '')
      );
    });
    return () => {
      sub.remove();
    };
  }, [isInitialized]);

  const handleApply = async () => {
    try {
      await ExpoLinphoneModule.setMediaEncryption(selected);
      await ExpoLinphoneModule.setMediaEncryptionMandatory(mandatory);
      appendLog(`Encryption applied: ${selected}, mandatory=${mandatory}`);
      await refreshCurrent();
    } catch (e: any) {
      appendLog(`Encryption Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  const handleVerify = async () => {
    if (!sas) return;
    try {
      await ExpoLinphoneModule.setAuthenticationTokenVerified(sas.callId, true);
      appendLog('ZRTP SAS marked as verified');
      setSas(null);
    } catch (e: any) {
      appendLog(`Encryption Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  return (
    <>
      <Text style={styles.section}>1c. Media Encryption (SRTP / ZRTP / DTLS)</Text>
      <View style={styles.row}>
        {ENCRYPTION_OPTIONS.map((option) => (
          <Button
            key={option}
            title={option}
            color={selected === option ? '#27ae60' : '#7f8c8d'}
            onPress={() => setSelected(option)}
          />
        ))}
        <Button
          title={`Mandatory: ${mandatory ? 'ON' : 'OFF'}`}
          color={mandatory ? '#e67e22' : '#7f8c8d'}
          onPress={() => setMandatory((v) => !v)}
        />
      </View>

      <View style={styles.row}>
        <Button title="Apply Encryption" disabled={!isInitialized} onPress={handleApply} />
        <Button title="Refresh" color="#7f8c8d" disabled={!isInitialized} onPress={refreshCurrent} />
      </View>

      <Text style={styles.info}>
        Current policy: {current ?? '(unknown)'}
        {mandatory ? ' · mandatory' : ''}
      </Text>

      {sas?.authenticationToken ? (
        <View style={styles.sasBox}>
          <Text style={styles.sasText}>ZRTP SAS: {sas.authenticationToken}</Text>
          <Button title="SAS Matches — Verify" onPress={handleVerify} />
        </View>
      ) : null}
    </>
  );
};

export default Encryption;

const styles = StyleSheet.create({
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
  info: { fontSize: 12, color: '#444', fontFamily: 'monospace' },
  sasBox: {
    borderWidth: 1,
    borderColor: '#27ae60',
    borderRadius: 6,
    padding: 10,
    marginVertical: 6,
    gap: 8,
  },
  sasText: { fontSize: 16, fontWeight: '700', fontFamily: 'monospace' },
});