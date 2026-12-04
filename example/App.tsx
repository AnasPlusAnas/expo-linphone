import { useEffect, useState } from 'react';
import { ScrollView, StyleSheet, Text } from 'react-native';
import ExpoLinphoneModule, {
  CallSnapshot,
  CallStateEvent,
  CallTransferStateEvent,
  ConferenceStateEvent,
  RegistrationStateEvent,
} from 'expo-linphone';
import AccountReg from './components/AccountReg';
import CoreInit from './components/CoreInit';
import AudioCall from './components/AudioCall';
import Conference from './components/Conference';
import Dtmf from './components/Dtmf';

export default function App() {
  const [regStatus, setRegStatus] = useState('None');
  const [callStatus, setCallStatus] = useState('Idle');
  const [snapshot, setSnapshot] = useState<CallSnapshot>(() =>
    ExpoLinphoneModule.getCallSnapshot()
  );
  const [eventLog, setEventLog] = useState<string[]>([]);

  const appendLog = (line: string) => {
    console.log(`[${new Date().toLocaleTimeString()}] ${line}`);
    setEventLog((prev) => [`[${new Date().toLocaleTimeString()}] ${line}`, ...prev]);
  };

  const refreshSnapshot = () => {
    console.log('PREV CALL SNAPSHOT:', JSON.stringify(snapshot, null, 2));
    const next = ExpoLinphoneModule.getCallSnapshot();
    setSnapshot(next);
    console.log('NEXT CALL SNAPSHOT:', JSON.stringify(next, null, 2));
    return next;
  };

  useEffect(() => {
    const regSub = ExpoLinphoneModule.addListener(
      'onRegistrationStateChanged',
      (event: RegistrationStateEvent) => {
        setRegStatus(`${event.state} (${event.message})`);
        appendLog(`REG ${event.identity} -> ${event.state}: ${event.message}`);
      }
    );

    const callSub = ExpoLinphoneModule.addListener(
      'onCallStateChanged',
      (event: CallStateEvent) => {
        setCallStatus(`${event.direction} | ${event.state} (${event.remoteAddress})`);
        appendLog(`CALL [${event.callId.slice(0, 8)}] ${event.remoteAddress} -> ${event.state}`);
        refreshSnapshot();
      }
    );

    const confSub = ExpoLinphoneModule.addListener(
      'onConferenceStateChanged',
      (event: ConferenceStateEvent) => {
        const next = refreshSnapshot();
        appendLog(
          `CONF -> ${event.state} (participants: ${event.participantCount}, inConf: ${event.isInConference}, calls: ${next.calls.length})`
        );
      }
    );

    const transferSub = ExpoLinphoneModule.addListener(
      'onCallTransferStateChanged',
      (event: CallTransferStateEvent) => {
        appendLog(`TRANSFER [${event.callId.slice(0, 8)}] ${event.remoteAddress} -> ${event.state}`);
        refreshSnapshot();
      }
    );

    return () => {
      regSub.remove();
      callSub.remove();
      confSub.remove();
      transferSub.remove();
    };
  }, []);

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <CoreInit
        regStatus={regStatus}
        callStatus={callStatus}
        setRegStatus={setRegStatus}
        setCallStatus={setCallStatus}
        refreshSnapshot={refreshSnapshot}
      />

      <AccountReg setRegStatus={setRegStatus} />

      <AudioCall
        appendLog={appendLog}
        snapshot={snapshot}
        refreshSnapshot={refreshSnapshot}
      />

      <Conference
        appendLog={appendLog}
        conference={snapshot.conference}
        refreshSnapshot={refreshSnapshot}
      />

      <Dtmf appendLog={appendLog} />

      <Text style={styles.section}>Event Log:</Text>
      {eventLog.map((line, i) => (
        <Text key={i} style={styles.logLine}>
          {line}
        </Text>
      ))}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: 24, paddingTop: 54, gap: 8 },
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  logLine: { fontSize: 12, color: '#444', fontFamily: 'monospace' },
});
