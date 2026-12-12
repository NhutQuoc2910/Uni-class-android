package com.ppquang06.uniclassapp.utils;

import android.os.Handler;

import com.ppquang06.uniclassapp.data.api.StompWebSocketClient;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Main-thread subscription owned by the foreground student screen. */
final class NotificationSubscription {
    private static final String DESTINATION = "/user/queue/notifications";
    private static final long HANDSHAKE_TIMEOUT_MS = 10_000L;
    private static final long RETRY_DELAY_MS = 5_000L;

    private final BiConsumer<Runnable, Long> schedule;
    private final Consumer<Runnable> cancel;
    private final Supplier<String> currentToken;
    private final Supplier<StompWebSocketClient> createSocket;
    private final Runnable refresh;

    private String token;
    private StompWebSocketClient socket;
    private final Runnable reconnect = this::connect;
    private final Runnable handshakeTimeout = () -> retry(socket);

    NotificationSubscription(Handler handler, Supplier<String> currentToken, Runnable refresh) {
        this(handler::postDelayed, handler::removeCallbacks, currentToken, StompWebSocketClient::new, refresh);
    }

    NotificationSubscription(BiConsumer<Runnable, Long> schedule, Consumer<Runnable> cancel,
                             Supplier<String> currentToken, Supplier<StompWebSocketClient> createSocket,
                             Runnable refresh) {
        this.schedule = schedule;
        this.cancel = cancel;
        this.currentToken = currentToken;
        this.createSocket = createSocket;
        this.refresh = refresh;
    }

    void start() {
        if (token != null) return;
        String nextToken = currentToken.get();
        if (nextToken == null || nextToken.trim().isEmpty()) return;
        token = nextToken;
        connect();
    }

    void stop() {
        token = null;
        cancel.accept(reconnect);
        disconnect();
    }

    private void connect() {
        if (!hasCurrentSession()) return;
        StompWebSocketClient attempt = createSocket.get();
        socket = attempt;
        schedule.accept(handshakeTimeout, HANDSHAKE_TIMEOUT_MS);
        attempt.connect(StompWebSocketClient.getDefaultWebSocketUrl(), token, new StompWebSocketClient.StompListener() {
            @Override
            public void onConnected() {
                if (!isCurrent(attempt)) return;
                cancel.accept(handshakeTimeout);
                attempt.subscribe(DESTINATION, payload -> {
                    if (isCurrent(attempt)) refresh.run();
                });
                // Reconcile events missed while the socket was down.
                refresh.run();
            }

            @Override
            public void onError(Throwable error) {
                retry(attempt);
            }

            @Override
            public void onDisconnected() {
                retry(attempt);
            }
        });
    }

    private void retry(StompWebSocketClient attempt) {
        if (!isCurrent(attempt)) return;
        disconnect();
        schedule.accept(reconnect, RETRY_DELAY_MS);
    }

    private boolean isCurrent(StompWebSocketClient attempt) {
        return attempt != null && attempt == socket && hasCurrentSession();
    }

    private boolean hasCurrentSession() {
        if (token != null && token.equals(currentToken.get())) return true;
        stop();
        return false;
    }

    private void disconnect() {
        cancel.accept(handshakeTimeout);
        StompWebSocketClient previous = socket;
        socket = null;
        if (previous != null) previous.disconnect();
    }
}
