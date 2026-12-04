import { Button, StyleSheet, Text, View } from 'react-native';
import ExpoLinphoneModule, { ConferenceInfo } from 'expo-linphone';

type ConferenceProps = {
  appendLog: (line: string) => void;
  conference: ConferenceInfo | null;
  refreshSnapshot: () => void;
};

const Conference = ({ appendLog, conference, refreshSnapshot }: ConferenceProps) => {
  return (
    <>
      <Text style={styles.section}>
        4. Conference{' '}
        {conference ? `(${conference.state} | ${conference.participantCount} participants)` : '(None)'}
      </Text>
      <View style={styles.row}>
        <Button
          title="Merge Calls"
          color="#8e44ad"
          onPress={async () => {
            try {
              await ExpoLinphoneModule.mergeCallsIntoConference();
            } catch (e: any) {
              appendLog(`Merge Error [${e.code ?? 'ERR'}]: ${e.message}`);
            }
          }}
        />

        <Button
          title={conference?.isInConference ? 'Leave Conf' : 'Enter Conf'}
          onPress={async () => {
            try {
              if (conference?.isInConference) {
                await ExpoLinphoneModule.leaveConference();
              } else {
                await ExpoLinphoneModule.enterConference();
              }
              refreshSnapshot();
            } catch (e: any) {
              appendLog(`Conf Toggle Error: ${e.message}`);
            }
          }}
        />

        <Button
          title="End Conf"
          color="#c0392b"
          onPress={async () => {
            try {
              await ExpoLinphoneModule.terminateConference();
              refreshSnapshot();
            } catch (e: any) {
              appendLog(`End Conf Error: ${e.message}`);
            }
          }}
        />
      </View>
    </>
  );
};

export default Conference;

const styles = StyleSheet.create({
  section: { fontSize: 16, fontWeight: '700', marginTop: 10 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginVertical: 4 },
});
