// SPDX-License-Identifier: Apache-2.0
package io.github.trusselo.echozigbee;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Reads /dev/socket/lidar_zigbee on a thread of its own and connects again when it closes. */
final class SocketLink implements RadioLink, Runnable {
    private static final long RETRY_MS = 5000;
    private final Listener listener;
    private final Thread thread = new Thread(this, "echo-zigbee-router");
    private LocalSocket socket;
    private boolean closed;

    SocketLink(Listener listener) {
        this.listener = listener;
        thread.setDaemon(true);
        thread.start();
    }

    @Override public void run() {
        while (true) {
            LocalSocket s = new LocalSocket();
            try {
                s.connect(new LocalSocketAddress("lidar_zigbee", LocalSocketAddress.Namespace.RESERVED));
                synchronized (this) {
                    if (closed) return;
                    socket = s;
                }
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
                String line;
                while ((line = in.readLine()) != null) listener.onLine(line);
            } catch (IOException e) {
                // Reported as down below.
            } finally {
                shut(s);
            }
            synchronized (this) {
                socket = null;
                if (closed) return;
            }
            listener.onDown();
            try {
                Thread.sleep(RETRY_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    @Override public synchronized boolean send(String command) {
        if (socket == null) return false;
        try {
            socket.getOutputStream().write((command + "\n").getBytes(StandardCharsets.US_ASCII));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Override public void close() {
        synchronized (this) {
            closed = true;
            if (socket != null) shut(socket);
        }
        thread.interrupt();
    }

    private static void shut(LocalSocket s) {
        // close() alone does not end a read in progress on another thread.
        try { s.shutdownInput(); } catch (IOException e) { /* not connected */ }
        try { s.close(); } catch (IOException e) { /* already closed */ }
    }
}
