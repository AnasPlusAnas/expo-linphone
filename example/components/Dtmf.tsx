import React from 'react';
import { Button, StyleSheet, Text, View } from 'react-native';
import ExpoLinphoneModule, { DtmfDigit } from 'expo-linphone';

type DtmfProps = {
  isInitialized: boolean;
  appendLog: (line: string) => void;
};

const Dtmf = ({ isInitialized, appendLog }: DtmfProps) => {
  const dtmfRows: DtmfDigit[][] = [
    ['1', '2', '3'],
    ['4', '5', '6'],
    ['7', '8', '9'],
    ['*', '0', '#'],
  ];

  const handleDtmf = async (digit: DtmfDigit) => {
    try {
      await ExpoLinphoneModule.sendDtmf(digit);
      appendLog(`DTMF sent: ${digit}`);
    } catch (e: any) {
      appendLog(`DTMF Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  return (
    <>
      <Text style={styles.section}>5. DTMF Keypad</Text>
      {dtmfRows.map((row, rowIndex) => (
        <View key={rowIndex} style={styles.row}>
          {row.map((digit) => (
            <Button
              key={digit}
              title={`  ${digit}  `}
              disabled={!isInitialized}
              onPress={() => handleDtmf(digit)}
            />
          ))}
        </View>
      ))}
    </>
  );
};

export default Dtmf;

const styles = StyleSheet.create({
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
});
