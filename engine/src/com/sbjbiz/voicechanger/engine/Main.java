package com.sbjbiz.voicechanger.engine;

import com.genymobile.scrcpy.Workarounds;
import com.genymobile.scrcpy.util.Ln;

import android.annotation.SuppressLint;
import android.os.Looper;
import android.system.Os;

import java.lang.reflect.Field;

/**
 * Voice Changer's engine. Started by the app over its own debugging
 * connection with app_process, so it runs as the shell user, which is what
 * lets it hand other apps a changed microphone. Listens on 127.0.0.1 only.
 *
 * The scrcpy pieces under com.genymobile.scrcpy come from scrcpy
 * (Apache-2.0) by way of JemRec.
 */
public final class Main {

    private Main() {
    }

    static final String APP_PACKAGE = "com.sbjbiz.voicechanger";
    static final int DEFAULT_PORT = 41587;
    static final String VERSION = "1";

    static volatile String token = "";

    @SuppressLint("DiscouragedPrivateApi")
    @SuppressWarnings("LockOnNonEnclosingClassLiteral")
    private static void prepareMainLooper() {
        Looper.prepare();
        synchronized (Looper.class) {
            try {
                Field field = Looper.class.getDeclaredField("sMainLooper");
                field.setAccessible(true);
                field.set(null, Looper.myLooper());
            } catch (ReflectiveOperationException e) {
                throw new LinkageError(e.getMessage(), e);
            }
        }
    }

    public static void main(String... args) {
        prepareMainLooper();
        Ln.initLogLevel(Ln.Level.INFO);
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> Ln.e("uncaught on " + thread.getName(), error));
        Workarounds.apply();
        try {
            Os.umask(0077);
        } catch (Throwable ignored) {
            // Best effort.
        }

        int port = DEFAULT_PORT;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }
        String t = System.getenv("VC_TOKEN");
        token = t == null ? "" : t;
        Engine.restore(System.getenv("VC_EFFECT"), System.getenv("VC_SCOPE"), System.getenv("VC_HEAR"), System.getenv("VC_ON"));

        final int bound = port;
        Thread acceptor = new Thread(() -> Server.acceptLoop(bound), "vc-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
        Ln.i("voice changer engine " + VERSION + " listening on 127.0.0.1:" + port);
        Looper.loop();
    }
}
