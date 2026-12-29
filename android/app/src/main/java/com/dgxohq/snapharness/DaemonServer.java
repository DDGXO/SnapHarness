package com.dgxohq.snapharness;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Server socket JSON-lines dengan dua transport pilihan pengguna:
 * ADB mendengar di 127.0.0.1 untuk adb forward, Tailscale mendengar
 * di alamat CGNAT 100.64.0.0/10 HP ini. Mode Tailscale tanpa alamat
 * Tailscale tidak bind apa pun dan tidak diam-diam pindah ke loopback;
 * ia menunggu sambil melaporkan statusnya. Ganti setting langsung
 * menutup socket lama dan bind ulang sesuai mode baru.
 *
 * Session acak per proses daemon: restart menghasilkan session baru
 * sehingga ref lama terdeteksi stale. Eksekusi perintah dikunci
 * global (health dikecualikan supaya tetap bisa menjawab), baris
 * request dibatasi 64 KiB, JSON rusak dijawab protocol_error, dan
 * bind dicoba ulang tanpa batas selama service hidup, backoff
 * dibatasi 4 detik; health melaporkan bound=false selama belum bind.
 */
public final class DaemonServer implements Runnable {
    public static final int PORT = 49321;
    private static final int MAX_LINE_BYTES = 64 * 1024;
    private static final int MAX_DISCARD_BYTES = 1024 * 1024;

    private final String session = UUID.randomUUID().toString().substring(0, 8);
    private final Context context;
    private static volatile String activeBind = "daemon belum jalan";
    private volatile int bindGeneration;
    private SharedPreferences.OnSharedPreferenceChangeListener prefListener;
    private final ScreenState screen;
    private final ResponseFactory responses;
    private final CommandHandler handler;
    private final Object commandLock = new Object();
    private volatile boolean running;
    private volatile boolean bound;
    private Thread thread;
    private ServerSocket serverSocket;

    public DaemonServer(SnapshotService service) {
        this.context = service.getApplicationContext();
        RefRegistry registry = new RefRegistry();
        ActionRunner runner = new ActionRunner(service);
        this.screen = new ScreenState(service, registry);
        this.responses = new ResponseFactory(session, registry, screen);
        WaitEngine waitEngine = new WaitEngine(screen, responses);
        TapVerifier tapVerifier = new TapVerifier(
                runner, screen, responses, waitEngine, registry);
        AppLauncher launcher = new AppLauncher(service, runner, screen, responses);
        BackgroundRouter background =
                new BackgroundRouter(service, responses);
        this.handler = new CommandHandler(screen, runner, responses,
                waitEngine, tapVerifier, launcher, registry, background);
    }

    public String session() {
        return session;
    }

    public boolean isBound() {
        return bound;
    }

    /** Alamat dengar sekarang, untuk ditampilkan di UI. */
    public static String activeBind() {
        return activeBind;
    }

    /** Idempotent: start berulang tidak membuat thread kedua. */
    public synchronized void start() {
        if (running && thread != null && thread.isAlive()) {
            return;
        }
        running = true;
        prefListener = (prefs, key) -> restartBind();
        TransportSetting.prefs(context)
                .registerOnSharedPreferenceChangeListener(prefListener);
        thread = new Thread(this, "sh-daemon");
        thread.start();
    }

    /** Tutup socket sekarang; loop bind ulang membaca mode terbaru. */
    private void restartBind() {
        bindGeneration++;
        bound = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (Exception ignored) {
        }
        if (thread != null && thread != Thread.currentThread()) {
            thread.interrupt();
        }
    }

    public synchronized void stop() {
        running = false;
        bound = false;
        activeBind = "daemon belum jalan";
        if (prefListener != null) {
            TransportSetting.prefs(context)
                    .unregisterOnSharedPreferenceChangeListener(prefListener);
            prefListener = null;
        }
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void run() {
        long backoffMs = 250;
        int attempt = 0;
        while (running) {
            int generation = bindGeneration;
            attempt++;
            try {
                InetAddress bindAddress = resolveBindAddress();
                if (bindAddress == null) {
                    // Mode Tailscale tapi alamatnya tidak ketemu:
                    // jangan bind apa pun, jangan pindah ke loopback.
                    bound = false;
                    activeBind = "mode Tailscale, alamat Tailscale "
                            + "tidak ketemu, daemon tidak mendengar";
                    Thread.sleep(2000);
                    continue;
                }
                serverSocket = new ServerSocket(PORT, 4, bindAddress);
                bound = true;
                activeBind = bindAddress.getHostAddress() + ":" + PORT
                        + (TransportSetting.isTailscale(context)
                                ? " (Tailscale)" : " (ADB)");
                backoffMs = 250;
                while (running && generation == bindGeneration) {
                    Socket client = serverSocket.accept();
                    new Thread(() -> serve(client), "sh-client").start();
                }
                if (!running) {
                    return;
                }
            } catch (Exception error) {
                bound = false;
                try {
                    if (serverSocket != null) {
                        serverSocket.close();
                    }
                } catch (Exception ignored) {
                }
                if (!running) {
                    return;
                }
                if (generation != bindGeneration) {
                    // Setting transport diganti: bind ulang seketika.
                    backoffMs = 250;
                    continue;
                }
                android.util.Log.e("sh-daemon",
                        "bind gagal percobaan " + attempt, error);
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException interrupted) {
                    if (generation != bindGeneration && running) {
                        backoffMs = 250;
                        continue;
                    }
                    Thread.currentThread().interrupt();
                    return;
                }
                backoffMs = Math.min(backoffMs * 2, 4000);
            }
        }
    }

    /**
     * Alamat bind sesuai mode: loopback untuk ADB, alamat Tailscale
     * HP untuk Tailscale, null kalau mode Tailscale tapi alamatnya
     * tidak ada.
     */
    private InetAddress resolveBindAddress() throws Exception {
        if (TransportSetting.isTailscale(context)) {
            return TransportSetting.tailscaleAddress();
        }
        return InetAddress.getByName("127.0.0.1");
    }

    private static final class LineTooLong extends Exception {
    }

    /** Baca satu baris dengan batas 64 KiB; kelebihan dibuang sampai newline. */
    private String readLineLimited(InputStream in)
            throws IOException, LineTooLong {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        boolean tooLong = false;
        int discarded = 0;
        int value;
        while ((value = in.read()) != -1) {
            if (value == '\n') {
                if (tooLong) {
                    throw new LineTooLong();
                }
                return buffer.toString(StandardCharsets.UTF_8.name());
            }
            if (tooLong) {
                discarded++;
                if (discarded > MAX_DISCARD_BYTES) {
                    throw new IOException("baris request terlalu panjang");
                }
                continue;
            }
            buffer.write(value);
            if (buffer.size() > MAX_LINE_BYTES) {
                tooLong = true;
                buffer.reset();
            }
        }
        if (tooLong) {
            throw new LineTooLong();
        }
        return buffer.size() == 0
                ? null : buffer.toString(StandardCharsets.UTF_8.name());
    }

    private JSONObject handleLine(String line) {
        JSONObject request;
        try {
            request = new JSONObject(line);
        } catch (Exception error) {
            return responses.error(null, "protocol_error",
                    "JSON tidak valid: " + error.getMessage());
        }
        if ("health".equals(request.optString("cmd", ""))) {
            try {
                return responses.health(request.opt("id"), PORT, bound,
                        screen.rootAvailable(), screen.activePackage());
            } catch (Exception error) {
                return responses.error(request.opt("id"), "internal_error",
                        String.valueOf(error.getMessage()));
            }
        }
        synchronized (commandLock) {
            return handler.handle(request);
        }
    }

    private void serve(Socket client) {
        try (BufferedInputStream in = new BufferedInputStream(
                client.getInputStream());
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(
                     client.getOutputStream(), StandardCharsets.UTF_8))) {
            while (true) {
                String line;
                try {
                    line = readLineLimited(in);
                } catch (LineTooLong tooLong) {
                    out.write(responses.error(null, "protocol_error",
                            "baris request melebihi 64 KiB").toString());
                    out.write("\n");
                    out.flush();
                    continue;
                }
                if (line == null) {
                    break;
                }
                if (line.trim().isEmpty()) {
                    continue;
                }
                out.write(handleLine(line).toString());
                out.write("\n");
                out.flush();
            }
        } catch (Exception ignored) {
        } finally {
            try {
                client.close();
            } catch (Exception ignored) {
            }
        }
    }
}
