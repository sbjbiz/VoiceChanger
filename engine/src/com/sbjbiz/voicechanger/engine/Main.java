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
 * The pieces under com.genymobile.scrcpy come from scrcpy (Apache-2.0).
 */
public final class Main {

    private Main() {
    }

    static final String APP_PACKAGE = "com.sbjbiz.voicechanger";
    static final int DEFAULT_PORT = 41587;
    static final String VERSION = "3";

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
        final int bound = port;
        Thread acceptor = new Thread(() -> Server.acceptLoop(bound), "vc-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();

        // Off the main thread and after the server is up: registering the
        // voice route can wait on the main looper, which only runs once
        // Looper.loop() below has started. Run first, it hung the start.
        String effect = System.getenv("VC_EFFECT");
        String scope = System.getenv("VC_SCOPE");
        String hear = System.getenv("VC_HEAR");
        String on = System.getenv("VC_ON");
        Thread restore = new Thread(() -> Engine.restore(effect, scope, hear, on), "vc-restore");
        restore.setDaemon(true);
        restore.start();
        Ln.i("voice changer engine " + VERSION + " listening on 127.0.0.1:" + port);
        Looper.loop();
    }
}
