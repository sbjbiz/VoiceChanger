package com.sbjbiz.voicechanger.engine;

import com.genymobile.scrcpy.FakeContext;
import com.genymobile.scrcpy.util.Ln;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Process;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * The voice route and the microphone.
 *
 * ON registers an audio policy whose mix every other app's recording is
 * routed to (MIX_ROLE_INJECTOR). That opens no microphone. A watcher then
 * looks at who is recording, five times a second: while another app records,
 * the engine opens the real microphone, runs the effect and writes the
 * result into the mix; when they stop, it closes the microphone again.
 *
 * Android decides an app's routing when it starts recording, so ON reaches
 * apps that open their microphone after it.
 */
final class Engine {

    private Engine() {
    }

    static final int RATE = 48000;
    static final int FRAME = RATE / 100;
    private static final int USAGE_VIRTUAL_SOURCE = 15;
    private static final long POLL_MS = 200;
    private static final long CLOSE_AFTER_MS = 600;

    private static final Object LOCK = new Object();

    static volatile String effect = "deep";
    static volatile boolean hear;
    /** Packages that hear the new voice; empty for every app. */
    private static volatile String[] scope = new String[0];

    private static Object policy;
    private static Object mix;
    private static AudioTrack track;
    private static Thread watcher;
    private static volatile boolean armed;
    private static Capture capture;
    private static volatile String livePackages = "";

    /** Settings the app passed at launch, so a restarted engine picks up where it was. */
    static void restore(String effectName, String scopeSpec, String hearSpec, String on) {
        if (effectName != null && Fx.known(effectName)) {
            effect = effectName;
        }
        if (scopeSpec != null) {
            scope = parseScope(scopeSpec);
        }
        hear = "1".equals(hearSpec);
        if ("1".equals(on)) {
            Ln.i("restore: " + arm());
        }
    }

    static String arm() {
        synchronized (LOCK) {
            if (armed) {
                return "OK on";
            }
            try {
                register();
                armed = true;
                watcher = new Thread(Engine::watch, "vc-watch");
                watcher.setDaemon(true);
                watcher.start();
                Ln.i("armed, effect " + effect);
                return "OK on";
            } catch (Throwable t) {
                Ln.e("could not arm", t);
                releasePolicy();
                return "FAILED " + oneLine(t);
            }
        }
    }

    static String disarm() {
        synchronized (LOCK) {
            armed = false;
            stopCapture();
            if (watcher != null) {
                watcher.interrupt();
                watcher = null;
            }
            releasePolicy();
            livePackages = "";
            return "OK off";
        }
    }

    static String setEffect(String name) {
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (!Fx.known(key)) {
            return "UNKNOWN effect " + key;
        }
        effect = key;
        return "OK " + key;
    }

    static String setHear(boolean on) {
        hear = on;
        return "OK hear " + (on ? 1 : 0);
    }

    static String setScope(String spec) {
        scope = parseScope(spec);
        synchronized (LOCK) {
            if (armed) {
                // The rule changes, so the policy is built again.
                disarm();
                String r = arm();
                if (!r.startsWith("OK")) {
                    return r;
                }
            }
        }
        return "OK scope " + (scope.length == 0 ? "all" : String.join(",", scope));
    }

    static String status() {
        boolean live = capture != null;
        return "STATUS " + (armed ? "on" : "off") + " " + effect + " " + (live ? "live" : "idle")
                + " " + (live && !livePackages.isEmpty() ? livePackages : "-");
    }

    private static String[] parseScope(String spec) {
        if (spec == null || spec.isEmpty() || "all".equals(spec)) {
            return new String[0];
        }
        List<String> out = new ArrayList<>();
        for (String p : spec.split(",")) {
            String s = p.trim();
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out.toArray(new String[0]);
    }

    // --- who is recording ----------------------------------------------------------

    private static void watch() {
        long quietSince = 0;
        AudioManager audio = (AudioManager) FakeContext.get().getSystemService(Context.AUDIO_SERVICE);
        int appUid = uidOf(Main.APP_PACKAGE);
        while (armed && !Thread.currentThread().isInterrupted()) {
            try {
                TreeSet<String> recording = othersRecording(audio, appUid);
                long now = System.currentTimeMillis();
                synchronized (LOCK) {
                    if (!armed) {
                        break;
                    }
                    if (!recording.isEmpty()) {
                        quietSince = 0;
                        livePackages = String.join(",", recording);
                        if (capture == null) {
                            startCapture();
                        }
                    } else if (capture != null) {
                        if (quietSince == 0) {
                            quietSince = now;
                        } else if (now - quietSince >= CLOSE_AFTER_MS) {
                            stopCapture();
                            livePackages = "";
                            quietSince = 0;
                        }
                    }
                }
            } catch (Throwable t) {
                Ln.w("watch: " + t);
            }
            Server.sleep(POLL_MS);
        }
    }

    private static TreeSet<String> othersRecording(AudioManager audio, int appUid) {
        TreeSet<String> names = new TreeSet<>();
        int ownSession = capture != null ? capture.session : -1;
        List<AudioRecordingConfiguration> list = audio.getActiveRecordingConfigurations();
        if (list == null) {
            return names;
        }
        PackageManager pm = FakeContext.get().getPackageManager();
        for (AudioRecordingConfiguration c : list) {
            if (c.getClientAudioSessionId() == ownSession) {
                continue;
            }
            int source = c.getClientAudioSource();
            if (source == MediaRecorder.AudioSource.VOICE_CALL || source == MediaRecorder.AudioSource.VOICE_UPLINK
                    || source == MediaRecorder.AudioSource.VOICE_DOWNLINK || source == MediaRecorder.AudioSource.REMOTE_SUBMIX) {
                continue;
            }
            int uid = clientUid(c);
            if (uid == Process.myUid() || (appUid >= 0 && uid == appUid)) {
                continue;
            }
            String[] pkgs = uid >= 0 ? pm.getPackagesForUid(uid) : null;
            String name = pkgs != null && pkgs.length > 0 ? pkgs[0] : "app";
            if (scope.length > 0 && (pkgs == null || Arrays.stream(pkgs).noneMatch(p -> Arrays.asList(scope).contains(p)))) {
                continue;
            }
            names.add(name);
        }
        return names;
    }

    private static int clientUid(AudioRecordingConfiguration c) {
        try {
            Method m = AudioRecordingConfiguration.class.getMethod("getClientUid");
            return (Integer) m.invoke(c);
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int uidOf(String pkg) {
        try {
            return FakeContext.get().getPackageManager().getPackageUid(pkg, 0);
        } catch (Throwable t) {
            return -1;
        }
    }

    // --- the policy ------------------------------------------------------------------

    @SuppressLint({"PrivateApi", "WrongConstant"})
    private static void register() throws Exception {
        Class<?> ruleClass = Class.forName("android.media.audiopolicy.AudioMixingRule");
        Class<?> ruleBuilderClass = Class.forName("android.media.audiopolicy.AudioMixingRule$Builder");
        Object ruleBuilder = ruleBuilderClass.getConstructor().newInstance();
        ruleBuilderClass.getMethod("setTargetMixRole", int.class)
                .invoke(ruleBuilder, ruleClass.getField("MIX_ROLE_INJECTOR").getInt(null));
        Method addRule = ruleBuilderClass.getMethod("addMixRule", int.class, Object.class);
        int uidRule = ruleClass.getField("RULE_MATCH_UID").getInt(null);

        String[] chosen = scope;
        if (chosen.length > 0) {
            int added = 0;
            for (String pkg : chosen) {
                int uid = uidOf(pkg);
                if (uid >= 0) {
                    addRule.invoke(ruleBuilder, uidRule, Integer.valueOf(uid));
                    added++;
                }
            }
            if (added == 0) {
                // "Only apps I choose" with none chosen, or none installed:
                // route nothing, so every app keeps the real voice.
                Ln.i("no chosen app installed, nothing routed");
                return;
            }
        } else {
            int presetRule = ruleClass.getField("RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET").getInt(null);
            Method setPreset = AudioAttributes.Builder.class.getMethod("setCapturePreset", int.class);
            int[] presets = {
                MediaRecorder.AudioSource.DEFAULT,
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.CAMCORDER,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.UNPROCESSED,
                MediaRecorder.AudioSource.VOICE_PERFORMANCE,
            };
            for (int preset : presets) {
                AudioAttributes.Builder attributes = new AudioAttributes.Builder();
                setPreset.invoke(attributes, preset);
                addRule.invoke(ruleBuilder, presetRule, attributes.build());
            }
            Method exclude = ruleBuilderClass.getMethod("excludeMixRule", int.class, Object.class);
            exclude.invoke(ruleBuilder, uidRule, Integer.valueOf(Process.myUid()));
            int appUid = uidOf(Main.APP_PACKAGE);
            if (appUid >= 0) {
                exclude.invoke(ruleBuilder, uidRule, Integer.valueOf(appUid));
            }
        }
        Object rule = ruleBuilderClass.getMethod("build").invoke(ruleBuilder);

        Class<?> mixClass = Class.forName("android.media.audiopolicy.AudioMix");
        Class<?> mixBuilderClass = Class.forName("android.media.audiopolicy.AudioMix$Builder");
        Object mixBuilder = mixBuilderClass.getConstructor(ruleClass).newInstance(rule);
        mixBuilderClass.getMethod("setFormat", AudioFormat.class).invoke(mixBuilder, stereoOut());
        mixBuilderClass.getMethod("setRouteFlags", int.class)
                .invoke(mixBuilder, mixClass.getField("ROUTE_FLAG_LOOP_BACK").getInt(null));
        Object builtMix = mixBuilderClass.getMethod("build").invoke(mixBuilder);

        Class<?> policyClass = Class.forName("android.media.audiopolicy.AudioPolicy");
        Class<?> policyBuilderClass = Class.forName("android.media.audiopolicy.AudioPolicy$Builder");
        Object policyBuilder = policyBuilderClass.getConstructor(Context.class).newInstance(FakeContext.get());
        policyBuilderClass.getMethod("addMix", mixClass).invoke(policyBuilder, builtMix);
        Object builtPolicy = policyBuilderClass.getMethod("build").invoke(policyBuilder);

        Method registerMethod = AudioManager.class.getDeclaredMethod("registerAudioPolicyStatic", policyClass);
        registerMethod.setAccessible(true);
        int result = (int) registerMethod.invoke(null, builtPolicy);
        if (result != 0) {
            throw new IllegalStateException("Android refused the voice route (" + result + ")");
        }
        policy = builtPolicy;
        mix = builtMix;
        track = injectionTrack(builtPolicy, builtMix);
        Ln.i("voice route registered");
    }

    private static void releasePolicy() {
        if (track != null) {
            try {
                track.stop();
            } catch (Throwable ignored) {
                // Never played.
            }
            track.release();
            track = null;
        }
        if (policy != null) {
            try {
                Class<?> policyClass = Class.forName("android.media.audiopolicy.AudioPolicy");
                Method m = AudioManager.class.getDeclaredMethod("unregisterAudioPolicyAsyncStatic", policyClass);
                m.setAccessible(true);
                m.invoke(null, policy);
            } catch (Throwable t) {
                Ln.w("could not unregister the voice route: " + t);
            }
            policy = null;
            mix = null;
        }
    }

    private static AudioFormat stereoOut() {
        return new AudioFormat.Builder()
                .setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build();
    }

    @SuppressLint("WrongConstant")
    private static AudioTrack injectionTrack(Object builtPolicy, Object builtMix) throws Exception {
        Class<?> policyClass = Class.forName("android.media.audiopolicy.AudioPolicy");
        Class<?> mixClass = Class.forName("android.media.audiopolicy.AudioMix");
        Throwable first = null;
        try {
            AudioTrack t = (AudioTrack) policyClass.getMethod("createAudioTrackSource", mixClass).invoke(builtPolicy, builtMix);
            if (t != null && t.getState() == AudioTrack.STATE_INITIALIZED) {
                return t;
            }
            if (t != null) {
                t.release();
            }
        } catch (Throwable t) {
            first = t;
        }
        String registration = (String) mixClass.getMethod("getRegistration").invoke(builtMix);
        if (registration == null || registration.isEmpty()) {
            throw new IllegalStateException("no voice route track", first);
        }
        AudioAttributes.Builder attributes = new AudioAttributes.Builder().setUsage(USAGE_VIRTUAL_SOURCE);
        AudioAttributes.Builder.class.getMethod("addTag", String.class)
                .invoke(attributes, registration.startsWith("addr=") ? registration : "addr=" + registration);
        int buffer = Math.max(
                AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT),
                FRAME * 2 * 2 * 2);
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(attributes.build())
                .setAudioFormat(stereoOut())
                .setBufferSizeInBytes(buffer)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setContext(FakeContext.get())
                .build();
        if (t.getState() != AudioTrack.STATE_INITIALIZED) {
            t.release();
            throw new IllegalStateException("voice route track not ready", first);
        }
        return t;
    }

    // --- the live microphone ---------------------------------------------------------

    private static void startCapture() {
        if (track == null) {
            return; // nothing routed, so nobody to speak to
        }
        try {
            capture = Capture.start(track);
            Ln.i("live: mic on for " + livePackages);
        } catch (Throwable t) {
            Ln.e("live: could not open the mic", t);
            capture = null;
        }
    }

    private static void stopCapture() {
        if (capture != null) {
            capture.stop();
            capture = null;
            Ln.i("live: mic off");
        }
    }

    private static final class Capture implements Runnable {
        final AudioRecord mic;
        final AudioTrack out;
        final int session;
        AudioTrack monitor;
        volatile boolean running = true;
        final Thread thread;

        private Capture(AudioRecord mic, AudioTrack out) {
            this.mic = mic;
            this.out = out;
            this.session = mic.getAudioSessionId();
            this.thread = new Thread(this, "vc-live");
            this.thread.setDaemon(true);
        }

        @SuppressLint({"MissingPermission", "WrongConstant"})
        static Capture start(AudioTrack out) {
            AudioFormat format = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build();
            AudioRecord mic = new AudioRecord.Builder()
                    .setContext(FakeContext.get())
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(4 * AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT))
                    .build();
            mic.startRecording();
            if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                mic.release();
                throw new IllegalStateException("the microphone did not start");
            }
            out.play();
            Capture c = new Capture(mic, out);
            c.thread.start();
            return c;
        }

        @Override
        public void run() {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
            } catch (Throwable ignored) {
                // Normal priority still works.
            }
            short[] in = new short[FRAME];
            short[] stereo = new short[FRAME * 2];
            Fx fx = new Fx(RATE);
            boolean monitoring = false;
            try {
                while (running) {
                    int n = mic.read(in, 0, FRAME);
                    if (n < 0) {
                        Ln.w("live: mic read failed " + n);
                        break;
                    }
                    if (n == 0) {
                        continue;
                    }
                    fx.process(effect, in, n);
                    for (int i = 0; i < n; i++) {
                        stereo[2 * i] = in[i];
                        stereo[2 * i + 1] = in[i];
                    }
                    out.write(stereo, 0, n * 2);
                    if (hear != monitoring) {
                        monitoring = hear;
                        setMonitor(monitoring);
                    }
                    if (monitoring && monitor != null) {
                        monitor.write(in, 0, n);
                    }
                }
            } catch (Throwable t) {
                Ln.e("live: stopped by an error", t);
            } finally {
                running = false;
                setMonitor(false);
            }
        }

        private void setMonitor(boolean on) {
            if (on && monitor == null) {
                try {
                    monitor = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                            .setBufferSizeInBytes(Math.max(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO,
                                    AudioFormat.ENCODING_PCM_16BIT), FRAME * 2 * 4))
                            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                            .setContext(FakeContext.get())
                            .build();
                    monitor.play();
                } catch (Throwable t) {
                    Ln.w("live: no monitor: " + t);
                    monitor = null;
                }
            } else if (!on && monitor != null) {
                try {
                    monitor.stop();
                } catch (Throwable ignored) {
                    // Never played.
                }
                monitor.release();
                monitor = null;
            }
        }

        void stop() {
            running = false;
            try {
                mic.stop();
            } catch (Throwable ignored) {
                // Already stopped.
            }
            try {
                thread.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            mic.release();
            try {
                out.pause();
                out.flush();
            } catch (Throwable ignored) {
                // The route may be gone.
            }
        }
    }

    static String oneLine(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String text = root.getClass().getSimpleName() + (root.getMessage() == null ? "" : ": " + root.getMessage());
        return text.replace('\n', ' ');
    }
}
