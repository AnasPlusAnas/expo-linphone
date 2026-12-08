import React, { useEffect, useState } from 'react';
import {
  Button,
  Permission,
  PermissionsAndroid,
  Platform,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import ExpoLinphoneModule, { CallSnapshot, useAudioDevices } from 'expo-linphone';

type AudioCallProps = {
  isInitialized: boolean;
  appendLog: (line: string) => void;
  snapshot: CallSnapshot;
  refreshSnapshot: () => Promise<void>;
};

const AudioCall = ({ isInitialized, appendLog, snapshot, refreshSnapshot }: AudioCallProps) => {
  const [dialTarget, setDialTarget] = useState('');
  const { calls, isMuted } = snapshot;
  const { devices, refresh: refreshDevices } = useAudioDevices();

  useEffect(() => {
    if (isInitialized) {
      refreshDevices().catch(() => {});
    }
  }, [isInitialized, refreshDevices]);

  const ensureCallPermissions = async (): Promise<boolean> => {
    if (Platform.OS !== 'android') return true;
    const permissions: Permission[] = [PermissionsAndroid.PERMISSIONS.RECORD_AUDIO];
    if (Platform.Version >= 31) {
      permissions.push(PermissionsAndroid.PERMISSIONS.BLUETOOTH_CONNECT);
    }
    if (Platform.Version >= 33) {
      permissions.push(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
    }
    const results = await PermissionsAndroid.requestMultiple(permissions);
    return results[PermissionsAndroid.PERMISSIONS.RECORD_AUDIO] === PermissionsAndroid.RESULTS.GRANTED;
  };

  const handleCall = async () => {
    const hasMic = await ensureCallPermissions();
    if (!hasMic) {
      appendLog('Microphone permission denied');
      return;
    }
    try {
      await ExpoLinphoneModule.call(dialTarget.trim());
    } catch (e: any) {
      appendLog(`Call Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  const handleAnswer = async (callId?: string) => {
    const hasMic = await ensureCallPermissions();
    if (!hasMic) {
      appendLog('Microphone permission denied');
      return;
    }
    try {
      await ExpoLinphoneModule.answer(callId);
    } catch (e: any) {
      appendLog(`Answer Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  const handleHangup = async (callId?: string) => {
    try {
      await ExpoLinphoneModule.hangup(callId);
    } catch (e: any) {
      appendLog(`Hangup Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  const toggleMute = async () => {
    try {
      await ExpoLinphoneModule.setMuted(!isMuted);
      await refreshSnapshot();
    } catch (e: any) {
      appendLog(`Mute Error [${e.code ?? 'ERR'}]: ${e.message}`);
    }
  };

  return (
    <>
      <Text style={styles.section}>2. Audio Call</Text>
      <TextInput
        style={styles.input}
        placeholder="Extension or SIP URI (e.g. 1002 or sip:1002@sip.example.org)"
        autoCapitalize="none"
        value={dialTarget}
        onChangeText={setDialTarget}
      />

      <View style={styles.row}>
        <Button title="Call" color="#27ae60" disabled={!isInitialized} onPress={handleCall} />
        <Button title="Answer" color="#2980b9" disabled={!isInitialized} onPress={() => handleAnswer()} />
        <Button title="Hangup" color="#c0392b" disabled={!isInitialized} onPress={() => handleHangup()} />
      </View>
      <View style={styles.row}>
        <Button
          title={isMuted ? 'Unmute' : 'Mute'}
          disabled={!isInitialized}
          onPress={toggleMute}
        />
      </View>

      <Text style={styles.section}>Audio Output Route</Text>
      <View style={styles.row}>
        {devices
          .filter((d) => d.hasOutput)
          .map((d) => (
            <Button
              key={d.id}
              title={d.isCurrentOutput ? `[${d.name} (${d.type})]` : `${d.name} (${d.type})`}
              color={d.isCurrentOutput ? '#27ae60' : '#7f8c8d'}
              onPress={async () => {
                await ExpoLinphoneModule.setAudioDevice(d.id);
                await refreshDevices();
              }}
            />
          ))}
      </View>

      <Text style={styles.section}>3. Active Call Legs ({calls.length})</Text>
      {calls.map((c) => (
        <View key={c.callId} style={styles.legCard}>
          <Text style={styles.badge}>
            [{c.direction}] {c.displayName || c.remoteAddress} — {c.state}{' '}
            {c.iceState && c.iceState !== 'NotActivated' ? `[ICE: ${c.iceState}] ` : ''}
            {c.isInConference ? '(In Conf)' : ''}
          </Text>
          <View style={styles.row}>
            {c.state === 'IncomingReceived' && (
              <Button title="Answer" color="#2980b9" onPress={() => handleAnswer(c.callId)} />
            )}
            {c.isActive && !c.isInConference && (
              <Button
                title="Pause"
                color="#e67e22"
                onPress={() => ExpoLinphoneModule.pauseCall(c.callId)}
              />
            )}
            {c.isPaused && (
              <Button
                title="Resume"
                color="#27ae60"
                onPress={() => ExpoLinphoneModule.resumeCall(c.callId)}
              />
            )}
            {c.isInConference && (
              <Button
                title="Remove from Conf"
                color="#8e44ad"
                onPress={() => ExpoLinphoneModule.removeFromConference(c.callId)}
              />
            )}
            {(c.isActive || c.isPaused) && !c.isInConference && (
              <Button
                title="Blind Transfer"
                color="#16a085"
                onPress={async () => {
                  try {
                    await ExpoLinphoneModule.transferCall(c.callId, dialTarget.trim());
                  } catch (e: any) {
                    appendLog(`Transfer Error [${e.code ?? 'ERR'}]: ${e.message}`);
                  }
                }}
              />
            )}
            {calls.length === 2 && !c.isInConference && (
              <Button
                title="Attended Transfer -> Other"
                color="#2c3e50"
                onPress={async () => {
                  const otherCall = calls.find((other) => other.callId !== c.callId);
                  if (!otherCall) return;
                  try {
                    await ExpoLinphoneModule.attendedTransfer(c.callId, otherCall.callId);
                  } catch (e: any) {
                    appendLog(`Attended Transfer Error [${e.code ?? 'ERR'}]: ${e.message}`);
                  }
                }}
              />
            )}
            <Button title="Hangup" color="#c0392b" onPress={() => handleHangup(c.callId)} />
          </View>
        </View>
      ))}
    </>
  );
};

export default AudioCall;

const styles = StyleSheet.create({
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  badge: { fontSize: 13, fontWeight: '600', color: '#222' },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
  input: { borderWidth: 1, borderColor: '#ccc', borderRadius: 6, padding: 10 },
  legCard: { borderWidth: 1, borderColor: '#ddd', borderRadius: 8, padding: 10, gap: 6 },
});
