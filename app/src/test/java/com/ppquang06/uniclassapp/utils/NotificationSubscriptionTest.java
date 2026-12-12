package com.ppquang06.uniclassapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.ppquang06.uniclassapp.data.api.StompWebSocketClient;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class NotificationSubscriptionTest {

    private final Map<Runnable, Long> scheduled = new LinkedHashMap<>();
    private final List<TestSocket> sockets = new ArrayList<>();
    private String currentToken = "student-jwt";
    private int refreshes;
    private final NotificationSubscription subscription = new NotificationSubscription(
            scheduled::put, scheduled::remove, () -> currentToken, () -> {
                TestSocket socket = new TestSocket();
                sockets.add(socket);
                return socket;
            }, () -> refreshes++);

    @Test
    public void subscribesOnceAndRefreshesOnEventsAndReconnection() {
        subscription.start();
        subscription.start();
        assertEquals(1, sockets.size());
        TestSocket first = sockets.get(0);
        assertEquals("student-jwt", first.token);
        assertEquals(StompWebSocketClient.getDefaultWebSocketUrl(), first.url);

        first.listener.onConnected();
        assertEquals("/user/queue/notifications", first.destination);
        assertTrue(scheduled.isEmpty());
        assertEquals(1, refreshes);
        first.messageListener.onMessage("{\"id\":\"event-id\",\"data\":{\"type\":\"ANNOUNCEMENT\"}}");
        assertEquals(2, refreshes);

        first.listener.onError(new IllegalStateException());
        first.listener.onDisconnected();
        assertEquals(1, first.disconnects);
        runScheduled();
        TestSocket second = sockets.get(1);
        second.listener.onConnected();
        assertEquals("/user/queue/notifications", second.destination);
        assertEquals(3, refreshes);
    }

    @Test
    public void retriesWhenTheStompHandshakeTimesOut() {
        subscription.start();
        TestSocket first = sockets.get(0);

        runScheduled();
        assertEquals(1, first.disconnects);
        first.listener.onConnected();
        assertEquals(0, refreshes);
        runScheduled();
        assertEquals(2, sockets.size());
    }

    @Test
    public void stopCancelsRetryAndRejectsCallbacksFromThePreviousConnection() {
        subscription.start();
        TestSocket first = sockets.get(0);
        first.listener.onConnected();
        first.listener.onError(new IllegalStateException());
        subscription.stop();

        first.messageListener.onMessage("{}");
        first.listener.onConnected();
        assertEquals(1, refreshes);
        assertTrue(scheduled.isEmpty());

        subscription.start();
        assertEquals(2, sockets.size());
        subscription.stop();
        assertEquals(1, sockets.get(1).disconnects);
        assertTrue(scheduled.isEmpty());
    }

    @Test
    public void sessionChangeIgnoresAnOldSocketAndBlankSessionDoesNotConnect() {
        subscription.start();
        TestSocket first = sockets.get(0);
        first.listener.onConnected();
        currentToken = "new-student-jwt";

        first.messageListener.onMessage("{}");
        assertEquals(1, refreshes);
        assertEquals(1, first.disconnects);
        assertTrue(scheduled.isEmpty());

        currentToken = null;
        subscription.start();
        assertEquals(1, sockets.size());
    }

    private void runScheduled() {
        assertEquals(1, scheduled.size());
        Runnable task = scheduled.keySet().iterator().next();
        assertNotNull(scheduled.remove(task));
        task.run();
    }

    private static class TestSocket extends StompWebSocketClient {
        String token;
        String url;
        StompListener listener;
        String destination;
        StompMessageListener messageListener;
        int disconnects;

        @Override
        public void connect(String url, String token, StompListener listener) {
            this.token = token;
            this.url = url;
            this.listener = listener;
        }

        @Override
        public String subscribe(String destination, StompMessageListener listener) {
            this.destination = destination;
            this.messageListener = listener;
            return "sub-1";
        }

        @Override
        public void disconnect() {
            disconnects++;
        }
    }
}
