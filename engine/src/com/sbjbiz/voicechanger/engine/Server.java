package com.sbjbiz.voicechanger.engine;

import com.genymobile.scrcpy.util.Ln;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * One line in, one line out, on 127.0.0.1 only: "<token> <command>". The
 * token reaches the engine in its environment at launch, so only the app
 * that started it can drive it.
 */
final class Server {

    private Server() {
    }

    static void acceptLoop(int port) {
        ServerSocket server = null;
        for (int attempt = 0; attempt < 15 && server == null; attempt++) {
            try {
                server = new ServerSocket(port, 8, InetAddress.getByAddress(new byte[] {127, 0, 0, 1}));
            } catch (Exception e) {
                Ln.w("port " + port + " busy, retrying");
                sleep(400);
            }
        }
        if (server == null) {
            Ln.e("could not bind 127.0.0.1:" + port);
            System.exit(2);
            return;
        }
        while (true) {
            try {
                Socket client = server.accept();
                Thread t = new Thread(() -> serve(client), "vc-session");
                t.setDaemon(true);
                t.start();
            } catch (Throwable t) {
                Ln.e("accept failed", t);
                sleep(200);
            }
        }
    }

    private static void serve(Socket client) {
        try (Socket c = client) {
            c.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();
            String reply;
            if (line == null) {
                return;
            }
            int space = line.indexOf(' ');
            String given = space < 0 ? line : line.substring(0, space);
            String command = space < 0 ? "" : line.substring(space + 1).trim();
            if (Main.token.isEmpty() || !MessageDigest.isEqual(
                    given.getBytes(StandardCharsets.UTF_8), Main.token.getBytes(StandardCharsets.UTF_8))) {
                reply = "DENIED";
            } else {
                reply = run(command);
            }
            OutputStream out = c.getOutputStream();
            out.write((reply + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable t) {
            Ln.w("session ended: " + t);
        }
    }

    private static String run(String command) {
        String[] parts = command.split(" ", 2);
        String verb = parts[0];
        String arg = parts.length > 1 ? parts[1].trim() : "";
        switch (verb) {
            case "PING":
                return "PONG " + Main.VERSION;
            case "ON":
                return Engine.arm();
            case "OFF":
                return Engine.disarm();
            case "EFFECT":
                return Engine.setEffect(arg);
            case "SCOPE":
                return Engine.setScope(arg);
            case "HEAR":
                return Engine.setHear("1".equals(arg));
            case "STATUS":
                return Engine.status();
            case "QUIT":
                Engine.disarm();
                new Thread(() -> {
                    sleep(200);
                    System.exit(0);
                }).start();
                return "BYE";
            default:
                return "UNKNOWN " + verb;
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
