package com.ppquang06.uniclassapp.utils;

import android.content.Context;
import android.content.SharedPreferences;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import java.util.HashMap;
import java.util.Map;

/** UI overlays are scoped to the account; a durable mutation is serialized per notification. */
public final class NotificationReadState {
    private static final Map<String, Boolean> IN_FLIGHT = new HashMap<>();
    private static String scope(Context c) {
        var user = SessionManager.getInstance(c).getUser();
        return user == null ? "unknown" : String.valueOf(user.getId());
    }
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("notification_read_" + scope(c), Context.MODE_PRIVATE);
    }
    private static void changed(Context c) {
        c.sendBroadcast(new android.content.Intent("com.ppquang06.uniclassapp.NOTIFICATION_CHANGED").setPackage(c.getPackageName()));
    }
    public static void apply(Context c, NotificationItemResponse item) {
        if (item == null || item.getId() == null) return;
        SharedPreferences p = prefs(c);
        String id = item.getId();
        if (!p.contains(id)) return;
        boolean target = p.getBoolean(id, item.isUnread());
        // Keep the pending value until a server feed confirms it. Legacy items are local-only.
        if (id.startsWith("evt-") && !IN_FLIGHT.containsKey(scope(c) + ":" + id)
                && p.getBoolean(id + ":accepted", false) && item.isUnread() == target) {
            p.edit().remove(id).remove(id + ":accepted").apply();
        }
        item.setUnread(target);
        if (id.startsWith("evt-") && p.contains(id) && !p.getBoolean(id + ":accepted", false))
            send(c.getApplicationContext(), p, scope(c), id);
    }
    public static void save(Context context, NotificationItemResponse item) {
        if (item == null || item.getId() == null) return;
        Context c = context.getApplicationContext();
        String id = item.getId(), user = scope(c);
        SharedPreferences p = prefs(c);
        p.edit().putBoolean(id, item.isUnread()).remove(id + ":accepted").apply();
        if (id.startsWith("evt-")) send(c, p, user, id);
        changed(c);
    }
    private static void send(Context c, SharedPreferences p, String user, String id) {
        String key = user + ":" + id;
        if (!user.equals(scope(c)) || IN_FLIGHT.containsKey(key) || !p.contains(id)) return;
        boolean unread = p.getBoolean(id, true);
        IN_FLIGHT.put(key, unread);
        com.ppquang06.uniclassapp.data.api.ApiClient.getUserClassApiService(c).markNotificationRead(id, unread)
                .enqueue(new retrofit2.Callback<com.ppquang06.uniclassapp.data.model.ApiResponse<Boolean>>() {
            @Override public void onResponse(retrofit2.Call<com.ppquang06.uniclassapp.data.model.ApiResponse<Boolean>> call,
                    retrofit2.Response<com.ppquang06.uniclassapp.data.model.ApiResponse<Boolean>> response) {
                finish(response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && Boolean.TRUE.equals(response.body().getData()));
            }
            @Override public void onFailure(retrofit2.Call<com.ppquang06.uniclassapp.data.model.ApiResponse<Boolean>> call, Throwable t) { finish(false); }
            private void finish(boolean ok) {
                IN_FLIGHT.remove(key);
                if (!user.equals(scope(c))) return;
                if (p.contains(id) && p.getBoolean(id, !unread) != unread) {
                    send(c, p, user, id);
                } else if (ok) {
                    p.edit().putBoolean(id + ":accepted", true).apply();
                } else {
                    p.edit().remove(id).remove(id + ":accepted").apply();
                    android.widget.Toast.makeText(c, "Không đồng bộ được trạng thái thông báo. Vui lòng thử lại.", android.widget.Toast.LENGTH_SHORT).show();
                }
                changed(c);
            }
        });
    }
}
