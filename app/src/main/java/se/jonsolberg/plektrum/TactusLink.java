package se.jonsolberg.plektrum;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import com.garmin.android.connectiq.ConnectIQ;
import com.garmin.android.connectiq.IQApp;
import com.garmin.android.connectiq.IQDevice;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sends the tempo (and play/stop) to Tactus, the vibrating metronome for Garmin watches,
 * directly over Bluetooth through Garmin Connect (Connect IQ Mobile SDK). Does nothing on
 * phones without Garmin Connect; Tactus only follows when "Follow the phone" is on there.
 *
 * Message: {t: "tempo", bpm: Int, play: Boolean, from: "Plektrum"}
 *
 * Part of Plektrum. Licensed under the GNU General Public License v3.
 */
final class TactusLink {
    /** Tactus's application id (manifest.xml in jonsolberg/tactus). */
    private static final String TACTUS_ID = "b9bc9f85-fafa-444c-a3c9-f2f361773a8b";
    private static final String GARMIN_CONNECT = "com.garmin.android.apps.connectmobile";

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final IQApp app = new IQApp(TACTUS_ID);
    private static ConnectIQ ciq;
    private static boolean ready;
    private static String last;
    private static Map<String, Object> pending;

    private TactusLink() {
    }

    static void init(Context ctx) {
        if (ciq != null) return;
        Context c = ctx.getApplicationContext();
        try {
            c.getPackageManager().getPackageInfo(GARMIN_CONNECT, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return;
        }
        try {
            ciq = ConnectIQ.getInstance(c, ConnectIQ.IQConnectType.WIRELESS);
            ciq.initialize(c, false, new ConnectIQ.ConnectIQListener() {
                @Override
                public void onSdkReady() {
                    ready = true;
                    if (pending != null) deliver(pending);
                }

                @Override
                public void onInitializeError(ConnectIQ.IQSdkErrorStatus status) {
                    ready = false;
                }

                @Override
                public void onSdkShutDown() {
                    ready = false;
                }
            });
        } catch (Throwable t) {
            ciq = null;
        }
    }

    /** Sends only when something changed. */
    static synchronized void send(double bpm, boolean play) {
        if (ciq == null) return;
        int b = (int) Math.max(30, Math.min(250, Math.round(bpm)));
        String key = b + "|" + play;
        if (key.equals(last)) return;
        last = key;
        Map<String, Object> msg = new HashMap<>();
        msg.put("t", "tempo");
        msg.put("bpm", b);
        msg.put("play", play);
        msg.put("from", "Plektrum");
        if (ready) deliver(msg);
        else pending = msg;
    }

    private static void deliver(Map<String, Object> msg) {
        pending = null;
        main.post(() -> {
            if (ciq == null) return;
            try {
                List<IQDevice> devices = ciq.getConnectedDevices();
                if (devices == null) return;
                for (IQDevice d : devices) {
                    try {
                        ciq.sendMessage(d, app, msg, (device, iqApp, status) -> { });
                    } catch (Throwable ignored) {
                        // Tactus not installed on that watch
                    }
                }
            } catch (Throwable ignored) {
            }
        });
    }
}
