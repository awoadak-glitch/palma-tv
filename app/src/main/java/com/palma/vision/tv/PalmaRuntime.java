package com.palma.vision.tv;

import android.content.Context;
import android.content.res.AssetManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.CompletableFuture;
import org.json.JSONObject;

public final class PalmaRuntime {
    private static CompletableFuture<State> instance;
    public static final class State {
        final int port;
        final String token;
        State(int port, String token) { this.port = port; this.token = token; }
    }
    private static native int startNode(String[] arguments, String dataDirectory);

    static synchronized CompletableFuture<State> start(Context context) {
        if (instance != null) return instance;
        instance = new CompletableFuture<>();
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                File root = new File(app.getFilesDir(), "runtime-" + BuildConfig.VERSION_CODE);
                if (!new File(root, ".ready").isFile()) {
                    copyAssets(app.getAssets(), "node", root);
                    try (FileOutputStream output = new FileOutputStream(new File(root, ".ready"))) { output.write(1); }
                }
                File ready = new File(app.getFilesDir(), "runtime-ready.json");
                if (ready.exists() && !ready.delete()) throw new IOException("Runtime state is locked");
                byte[] random = new byte[32]; new SecureRandom().nextBytes(random);
                StringBuilder secret = new StringBuilder();
                for (byte value : random) secret.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
                String token = secret.toString();
                System.loadLibrary("node");
                System.loadLibrary("palma-runtime");
                new Thread(() -> {
                    try {
                        int exit = startNode(new String[]{"node", new File(root, "boot.mjs").getAbsolutePath(),
                                app.getFilesDir().getAbsolutePath(), token}, app.getFilesDir().getAbsolutePath());
                        if (!instance.isDone()) instance.completeExceptionally(new IOException("Runtime stopped: " + exit));
                    } catch (Throwable e) { instance.completeExceptionally(e); }
                }, "PalmaSources").start();
                for (int attempt = 0; attempt < 300; attempt++) {
                    if (ready.isFile()) {
                        JSONObject status = new JSONObject(readFile(ready));
                        int port = status.getInt("port");
                        if (port < 1 || port > 65535 || !token.equals(status.getString("token"))) throw new IOException("Invalid runtime state");
                        instance.complete(new State(port, token));
                        return;
                    }
                    if (instance.isDone()) return;
                    Thread.sleep(100);
                }
                throw new IOException("Source engine startup timed out");
            } catch (Throwable e) { instance.completeExceptionally(e); }
        }, "PalmaStartup").start();
        return instance;
    }

    static String readFile(File file) throws IOException {
        try (InputStream input = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) { if (out.size() + count > 65536) throw new IOException("File too large"); out.write(buffer, 0, count); }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void copyAssets(AssetManager assets, String path, File destination) throws IOException {
        String[] children = assets.list(path);
        if (children != null && children.length > 0) {
            if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Cannot create app directory");
            for (String name : children) copyAssets(assets, path + "/" + name, new File(destination, name));
        } else {
            try (InputStream input = assets.open(path); OutputStream output = new FileOutputStream(destination)) {
                byte[] buffer = new byte[16384]; int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
        }
    }
}
