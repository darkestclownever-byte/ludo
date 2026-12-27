package com.kptyagi.ludo.online;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONObject;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * WebSocket client for the Ludo online server (see /server in the repo).
 * Callbacks arrive on OkHttp's background thread; the UI must switch to the main thread.
 */
public final class OnlineClient {

    public interface Listener {
        void onConnected();

        void onMessage(@NonNull JSONObject msg);

        void onDisconnected(@Nullable String reason);
    }

    private final OkHttpClient http = new OkHttpClient.Builder()
            .pingInterval(25, TimeUnit.SECONDS)
            .build();
    private final String url;
    private final Listener listener;
    private WebSocket socket;

    public OnlineClient(@NonNull String url, @NonNull Listener listener) {
        this.url = url;
        this.listener = listener;
    }

    public synchronized void connect() {
        if (socket != null) return;
        Request request = new Request.Builder().url(url).build();
        socket = http.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                listener.onConnected();
            }

            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    listener.onMessage(new JSONObject(text));
                } catch (Exception ignored) {
                    // Ignore malformed frames from the server.
                }
            }

            @Override
            public void onClosed(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
                synchronized (OnlineClient.this) {
                    socket = null;
                }
                listener.onDisconnected(reason);
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, @Nullable Response response) {
                synchronized (OnlineClient.this) {
                    socket = null;
                }
                listener.onDisconnected(t.getMessage());
            }
        });
    }

    public synchronized boolean send(@NonNull JSONObject message) {
        return socket != null && socket.send(message.toString());
    }

    public synchronized void close() {
        if (socket != null) {
            socket.close(1000, "client closed");
            socket = null;
        }
    }

    public synchronized boolean isConnected() {
        return socket != null;
    }
}
