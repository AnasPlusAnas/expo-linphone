import { useCallback, useEffect, useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { StatusBar } from 'expo-status-bar';
import ExpoLinphoneModule, {
  CallStateEvent,
  ConferenceStateEvent,
  useCallSnapshot,
  useRegistrationState,
} from 'expo-linphone';

import AccountReg from './components/AccountReg';
import AudioCall from './components/AudioCall';
import Conference from './components/Conference';
import CoreInit from './components/CoreInit';
import Dtmf from './components/Dtmf';
import Encryption from './components/Encryption';
import NatConfig from './components/NatConfig';

export default function App() {
  const [isInitialized, setIsInitialized] = useState(() => ExpoLinphoneModule.isInitialized());
  const { state: regStatus } = useRegistrationState();
  const { snapshot, refresh: refreshSnapshot } = useCallSnapshot();
  const [eventLog, setEventLog] = useState<string[]>([]);

  const appendLog = useCallback((line: string) => {
    console.log(`[${new Date().toLocaleTimeString()}] ${line}`);
    setEventLog((prev) => [`[${new Date().toLocaleTimeString()}] ${line}`, ...prev.slice(0, 49)]);
  }, []);

  useEffect(() => {
    ExpoLinphoneModule.getCallSnapshot().then((call) => {
      // console.log(JSON.stringify(call, null, 2));
    });
  }, [ExpoLinphoneModule.getCallSnapshot()]);

  useEffect(() => {
    const regSub = ExpoLinphoneModule.addListener('onRegistrationStateChanged', (event) => {
      appendLog(`Registration: ${event.state} (${event.message})`);
    });

    const callSub = ExpoLinphoneModule.addListener(
      'onCallStateChanged',
      (event: CallStateEvent) => {
        appendLog(
          `Call [${event.direction}] ${event.displayName || event.remoteAddress}: ${event.state} (${event.message})`
        );
      }
    );

    const confSub = ExpoLinphoneModule.addListener(
      'onConferenceStateChanged',
      (event: ConferenceStateEvent) => {
        appendLog(
          `Conference: ${event.state} (participants=${event.participantCount}, in=${event.isInConference})`
        );
      }
    );

    const transferSub = ExpoLinphoneModule.addListener('onCallTransferStateChanged', (event) => {
      appendLog(`Transfer ${event.remoteAddress}: ${event.state}`);
    });

    return () => {
      regSub.remove();
      callSub.remove();
      confSub.remove();
      transferSub.remove();
    };
  }, [appendLog]);

  const callStatus = snapshot.currentCall
    ? `${snapshot.currentCall.state} (${snapshot.currentCall.displayName || snapshot.currentCall.remoteAddress})`
    : snapshot.hasCalls
      ? `${snapshot.calls.length} paused call(s)`
      : 'Idle';

  return (
    <SafeAreaView style={styles.safeArea}>
      <StatusBar style="dark" />
      <ScrollView contentContainerStyle={styles.container}>
        <CoreInit
          isInitialized={isInitialized}
          setIsInitialized={setIsInitialized}
          regStatus={regStatus}
          callStatus={callStatus}
          refreshSnapshot={refreshSnapshot}
          appendLog={appendLog}
        />

        <AccountReg isInitialized={isInitialized} appendLog={appendLog} />

        <NatConfig isInitialized={isInitialized} appendLog={appendLog} />

        <Encryption isInitialized={isInitialized} appendLog={appendLog} />

        <AudioCall
          isInitialized={isInitialized}
          appendLog={appendLog}
          snapshot={snapshot}
          refreshSnapshot={refreshSnapshot}
        />

        <Conference
          isInitialized={isInitialized}
          appendLog={appendLog}
          conference={snapshot.conference}
          refreshSnapshot={refreshSnapshot}
        />

        <Dtmf isInitialized={isInitialized} appendLog={appendLog} />

        <View style={styles.logBox}>
          <Text style={styles.section}>6. Event Log</Text>
          {eventLog.map((line, index) => (
            <Text key={index} style={styles.logLine}>
              {line}
            </Text>
          ))}
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: '#fff' },
  container: { padding: 20, gap: 8 },
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  logBox: { marginTop: 12, paddingTop: 8, borderTopWidth: 1, borderTopColor: '#ddd', gap: 4 },
  logLine: { fontSize: 12, color: '#444', fontFamily: 'monospace' },
});
