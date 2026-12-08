import { useCallback, useEffect, useState } from 'react';

import {
  AudioDeviceInfo,
  CallSnapshot,
  RegistrationState,
  RegistrationStateEvent,
} from './ExpoLinphone.types';
import ExpoLinphoneModule from './ExpoLinphoneModule';

const EMPTY_SNAPSHOT: CallSnapshot = {
  hasCalls: false,
  currentCall: null,
  calls: [],
  conference: null,
  isMuted: false,
};

/**
 * Subscribes to Linphone SIP account registration state changes.
 */
export function useRegistrationState(): {
  state: RegistrationState;
  lastEvent: RegistrationStateEvent | null;
} {
  const [state, setState] = useState<RegistrationState>(() =>
    ExpoLinphoneModule.getRegistrationState()
  );
  const [lastEvent, setLastEvent] = useState<RegistrationStateEvent | null>(null);

  useEffect(() => {
    const sub = ExpoLinphoneModule.addListener('onRegistrationStateChanged', (event) => {
      setState(event.state);
      setLastEvent(event);
    });

    return () => {
      sub.remove();
    };
  }, []);

  return { state, lastEvent };
}

/**
 * Subscribes to call, conference, and transfer events and keeps a live CallSnapshot.
 */
export function useCallSnapshot(): {
  snapshot: CallSnapshot;
  refresh: () => Promise<void>;
} {
  const [snapshot, setSnapshot] = useState<CallSnapshot>(EMPTY_SNAPSHOT);

  const refresh = useCallback(async () => {
    if (!ExpoLinphoneModule.isInitialized()) {
      setSnapshot(EMPTY_SNAPSHOT);
      return;
    }
    const next = await ExpoLinphoneModule.getCallSnapshot();
    setSnapshot(next);
  }, []);

  useEffect(() => {
    let mounted = true;

    const safeRefresh = async () => {
      if (!ExpoLinphoneModule.isInitialized()) {
        if (mounted) setSnapshot(EMPTY_SNAPSHOT);
        return;
      }
      try {
        const next = await ExpoLinphoneModule.getCallSnapshot();
        if (mounted) setSnapshot(next);
      } catch {
        // Ignore transient native query errors on teardown
      }
    };

    safeRefresh().catch(() => {});

    const callSub = ExpoLinphoneModule.addListener('onCallStateChanged', () => {
      safeRefresh().catch(() => {});
    });
    const confSub = ExpoLinphoneModule.addListener('onConferenceStateChanged', () => {
      safeRefresh().catch(() => {});
    });
    const transferSub = ExpoLinphoneModule.addListener('onCallTransferStateChanged', () => {
      safeRefresh().catch(() => {});
    });

    return () => {
      mounted = false;
      callSub.remove();
      confSub.remove();
      transferSub.remove();
    };
  }, []);

  return { snapshot, refresh };
}

/**
 * Subscribes to available audio input/output device updates.
 */
export function useAudioDevices(): {
  devices: AudioDeviceInfo[];
  refresh: () => Promise<void>;
} {
  const [devices, setDevices] = useState<AudioDeviceInfo[]>([]);

  const refresh = useCallback(async () => {
    if (!ExpoLinphoneModule.isInitialized()) {
      setDevices([]);
      return;
    }
    const next = await ExpoLinphoneModule.getAvailableAudioDevices();
    setDevices(next);
  }, []);

  useEffect(() => {
    let mounted = true;

    const loadInitial = async () => {
      if (!ExpoLinphoneModule.isInitialized()) return;
      try {
        const next = await ExpoLinphoneModule.getAvailableAudioDevices();
        if (mounted) setDevices(next);
      } catch {
        // Ignore transient native query errors
      }
    };

    loadInitial().catch(() => {});

    const sub = ExpoLinphoneModule.addListener('onAudioDevicesChanged', (event) => {
      if (mounted) {
        setDevices(event.devices);
      }
    });

    return () => {
      mounted = false;
      sub.remove();
    };
  }, []);

  return { devices, refresh };
}
