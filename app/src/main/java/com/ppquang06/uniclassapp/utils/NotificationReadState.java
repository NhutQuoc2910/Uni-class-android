package com.ppquang06.uniclassapp.utils;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.utils.SessionManager.AuthSnapshot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Optimistic notification state on the main thread, for one authenticated session at a time. */
public final class NotificationReadState {
    public static final String ACTION_CHANGED = "com.ppquang06.uniclassapp.NOTIFICATION_CHANGED";

    private static final Sessions SESSIONS = new Sessions();

    private NotificationReadState() {}

    public static final class Feed {
        private final AuthSnapshot auth;
        private final Writes writes;
        private final long revision;

        private Feed(AuthSnapshot auth, Writes writes) {
            this.auth = auth;
            this.writes = writes;
            this.revision = writes.revision();
        }

        public boolean isCurrentSession(Context context) {
            return SessionManager.getInstance(context).isCurrent(auth);
        }

        public boolean apply(Context context, List<NotificationItemResponse> items) {
            if (!isCurrentSession(context) || !writes.accepts(revision)) return false;
            for (NotificationItemResponse item : items) {
                if (item == null || item.getId() == null) continue;
                if (isDurable(item.getId())) {
                    Boolean pending = writes.overlay(item.getId());
                    if (pending != null) item.setUnread(pending);
                } else {
                    applyLegacy(context, item);
                }
            }
            return true;
        }
    }

    public static Feed beginFeed(Context context) {
        AuthSnapshot auth = SessionManager.getInstance(context).captureAuth();
        return new Feed(auth, SESSIONS.forSession(auth));
    }

    public static void applyLegacy(Context context, NotificationItemResponse item) {
        if (item == null || item.getId() == null || isDurable(item.getId())) return;
        String account = SessionManager.getInstance(context).captureAuth().userId;
        if (account != null) {
            item.setUnread(preferences(context, account).getBoolean(item.getId(), item.isUnread()));
        }
    }

    public static void save(Context context, NotificationItemResponse item) {
        if (item == null || item.getId() == null) return;
        Context app = context.getApplicationContext();
        AuthSnapshot auth = SessionManager.getInstance(app).captureAuth();
        if (auth.userId == null || auth.token == null) return;

        String id = item.getId();
        if (isDurable(id)) {
            Writes writes = SESSIONS.forSession(auth);
            writes.choose(id, item.isUnread());
            send(app, auth, writes, id);
        } else {
            preferences(app, auth.userId).edit().putBoolean(id, item.isUnread()).apply();
        }
        changed(app);
    }

    private static void send(Context app, AuthSnapshot auth, Writes writes, String id) {
        if (!SessionManager.getInstance(app).isCurrent(auth)) return;
        Boolean unread = writes.take(id);
        if (unread == null) return;

        ApiClient.getScopedUserClassApiService(app, auth).markNotificationRead(id, unread)
                .enqueue(new Callback<ApiResponse<Boolean>>() {
                    @Override
                    public void onResponse(@NonNull Call<ApiResponse<Boolean>> call,
                                           @NonNull Response<ApiResponse<Boolean>> response) {
                        ApiResponse<Boolean> body = response.body();
                        finish(response.isSuccessful() && body != null && body.isSuccess()
                                && Boolean.TRUE.equals(body.getData()));
                    }

                    @Override
                    public void onFailure(@NonNull Call<ApiResponse<Boolean>> call, @NonNull Throwable error) {
                        finish(false);
                    }

                    private void finish(boolean accepted) {
                        if (!SessionManager.getInstance(app).isCurrent(auth)) return;
                        if (writes.finish(id, unread, accepted)) {
                            Toast.makeText(app, R.string.error_notification_read_sync, Toast.LENGTH_SHORT).show();
                        }
                        send(app, auth, writes, id);
                        changed(app);
                    }
                });
    }

    private static SharedPreferences preferences(Context context, String userId) {
        return context.getSharedPreferences("notification_read_" + userId, Context.MODE_PRIVATE);
    }

    private static boolean isDurable(String id) {
        return id.startsWith("evt-");
    }

    private static void changed(Context app) {
        app.sendBroadcast(new Intent(ACTION_CHANGED).setPackage(app.getPackageName()));
    }

    static final class Sessions {
        private Object auth;
        private Writes writes;

        Writes forSession(Object expected) {
            if (writes == null || auth != expected) {
                auth = expected;
                writes = new Writes();
            }
            return writes;
        }
    }

    static final class Writes {
        private final Map<String, Boolean> desired = new HashMap<>();
        private final Map<String, Boolean> inFlight = new HashMap<>();
        private long revision;

        void choose(String id, boolean unread) {
            desired.put(id, unread);
        }

        Boolean take(String id) {
            Boolean next = desired.get(id);
            if (next == null || inFlight.containsKey(id)) return null;
            inFlight.put(id, next);
            return next;
        }

        boolean finish(String id, boolean sent, boolean accepted) {
            inFlight.remove(id);
            // A response to a GET that started before this write resolved can carry the old value.
            revision++;
            if (!Boolean.valueOf(sent).equals(desired.get(id))) return false;
            desired.remove(id);
            return !accepted;
        }

        Boolean overlay(String id) {
            return desired.get(id);
        }

        long revision() {
            return revision;
        }

        boolean accepts(long feedRevision) {
            return feedRevision == revision;
        }
    }
}
