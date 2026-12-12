package com.ppquang06.uniclassapp.utils;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Uses the same notification feed for student STOMP updates and periodic fallback alerts. */
public final class RealtimeNotificationPoller {

    private static final long POLL_INTERVAL_MS = 8_000L;

    private final Context appContext;
    private final SessionManager session;
    private final NotificationAlerts alerts;
    private final NotificationSubscription subscription;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;

    private String activeToken;
    private String userScope;
    private Call<ApiResponse<List<NotificationItemResponse>>> inFlight;
    private boolean refreshPending;

    public RealtimeNotificationPoller(@NonNull Context context, boolean student) {
        appContext = context.getApplicationContext();
        session = SessionManager.getInstance(appContext);
        alerts = new NotificationAlerts(appContext);
        subscription = student ? new NotificationSubscription(handler, session::getToken, this::refresh) : null;
    }

    public void start() {
        if (activeToken != null || !session.isLoggedIn()) return;
        UserResponse user = session.getUser();
        if (user == null) return;
        userScope = user.getId() != null ? user.getId() : user.getEmail();
        if (userScope == null || userScope.trim().isEmpty()) return;
        activeToken = session.getToken();
        alerts.ensureChannels();
        refresh();
        if (subscription != null) subscription.start();
    }

    public void stop() {
        activeToken = null;
        userScope = null;
        if (subscription != null) subscription.stop();
        handler.removeCallbacks(poll);
        if (inFlight != null) inFlight.cancel();
        inFlight = null;
        refreshPending = false;
    }

    private void refresh() {
        if (!hasCurrentSession()) return;
        if (inFlight != null) {
            refreshPending = true;
            return;
        }
        handler.removeCallbacks(poll);
        inFlight = ApiClient.getUserClassApiService(appContext).getNotifications();
        inFlight.enqueue(new Callback<ApiResponse<List<NotificationItemResponse>>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<List<NotificationItemResponse>>> call,
                                   @NonNull Response<ApiResponse<List<NotificationItemResponse>>> response) {
                if (call != inFlight || !hasCurrentSession()) return;
                ApiResponse<List<NotificationItemResponse>> body = response.body();
                if (response.isSuccessful() && body != null && body.isSuccess() && body.getData() != null) {
                    alerts.publish(userScope, body.getData());
                }
                scheduleNextPoll();
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<NotificationItemResponse>>> call,
                                  @NonNull Throwable error) {
                if (call == inFlight && hasCurrentSession()) scheduleNextPoll();
            }
        });
    }

    private boolean hasCurrentSession() {
        if (activeToken != null && activeToken.equals(session.getToken())) return true;
        stop();
        return false;
    }

    private void scheduleNextPoll() {
        inFlight = null;
        handler.postDelayed(poll, refreshPending ? 0 : POLL_INTERVAL_MS);
        refreshPending = false;
    }
}
