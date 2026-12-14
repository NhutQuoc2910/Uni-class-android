package com.ppquang06.uniclassapp.ui.common.notifications;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.SavedStateHandle;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;

import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.ui.common.HomeViewModel;
import com.ppquang06.uniclassapp.utils.SessionManager;

import java.util.List;
import java.util.function.Consumer;

public final class SystemNotificationNavigation {
    public static final String SCHEME = "uniclass-alert";
    private static final String NOTIFICATION_ID = "notificationId";
    private static final String OWNER_ID = "notificationOwnerId";
    private static final String LEGACY_ATTENDANCE = "attendanceNotification";
    private static final String REQUEST = "systemNotificationRequest";

    private SystemNotificationNavigation() {}

    public static void putRequest(Intent intent, String notificationId, @Nullable String ownerId) {
        intent.putExtra(NOTIFICATION_ID, notificationId);
        intent.putExtra(OWNER_ID, NotificationNavigation.uuidOrNull(ownerId));
    }

    public static void copyRequest(@Nullable Intent source, Intent target) {
        Bundle request = readRequest(source);
        if (request != null) {
            putRequest(target, request.getString(NOTIFICATION_ID), request.getString(OWNER_ID));
        }
    }

    public static void clearRequest(@Nullable Intent intent) {
        if (intent == null) return;
        intent.removeExtra(NOTIFICATION_ID);
        intent.removeExtra(OWNER_ID);
        intent.removeExtra(LEGACY_ATTENDANCE);
        if (intent.getData() != null && SCHEME.equals(intent.getData().getScheme())) intent.setData(null);
    }

    public static void handleIntent(NavController nav, boolean lecturer, @Nullable Intent intent) {
        Bundle request = readRequest(intent);
        if (request == null) return;
        clearRequest(intent);

        int destination = NotificationNavigation.notificationsDestination(lecturer);
        NavDestination current = nav.getCurrentDestination();
        if (current == null || current.getId() != destination) {
            if (!nav.popBackStack(destination, false)) nav.navigate(destination);
        }
        nav.getBackStackEntry(destination).getSavedStateHandle().set(REQUEST, request);
    }

    public static void observeRequests(Fragment fragment, boolean lecturer, HomeViewModel viewModel,
                                       Consumer<NotificationItemResponse> openNotification) {
        NavController nav = NavHostFragment.findNavController(fragment);
        SavedStateHandle handle = nav.getBackStackEntry(NotificationNavigation.notificationsDestination(lecturer))
                .getSavedStateHandle();
        handle.<Bundle>getLiveData(REQUEST).observe(fragment.getViewLifecycleOwner(), request -> {
            if (request == null) return;
            SessionManager session = SessionManager.getInstance(fragment.requireContext());
            SessionManager.AuthSnapshot auth = session.captureAuth();
            if (!session.isLoggedIn() || !matchesOwner(request.getString(OWNER_ID), auth.userId)) {
                handle.set(REQUEST, null);
                NotificationNavigation.showUnavailable(fragment);
                return;
            }
            viewModel.loadNotificationsForTarget().observe(fragment.getViewLifecycleOwner(), state -> {
                if (state == null || (!state.isSuccess() && !state.isError()) || handle.get(REQUEST) != request) return;
                handle.set(REQUEST, null);
                String id = request.getString(NOTIFICATION_ID);
                NotificationItemResponse item = state.isSuccess() && session.isCurrent(auth)
                        ? findById(state.getData(), id) : null;
                if (item == null) NotificationNavigation.showUnavailable(fragment);
                else openNotification.accept(item);
            });
        });
    }

    private static boolean matchesOwner(@Nullable String owner, @Nullable String account) {
        return owner == null || owner.equals(NotificationNavigation.uuidOrNull(account));
    }

    @Nullable
    private static NotificationItemResponse findById(@Nullable List<NotificationItemResponse> items, String id) {
        if (items == null) return null;
        for (NotificationItemResponse item : items) {
            if (item != null && id.equals(item.getId())) return item;
        }
        return null;
    }

    @Nullable
    private static Bundle readRequest(@Nullable Intent intent) {
        if (intent == null) return null;
        String id = intent.getStringExtra(NOTIFICATION_ID);
        Uri data = intent.getData();
        if (id == null && data != null && SCHEME.equals(data.getScheme())) id = data.getSchemeSpecificPart();
        if (id == null) {
            String legacySession = NotificationNavigation.uuidOrNull(intent.getStringExtra(LEGACY_ATTENDANCE));
            if (legacySession != null) id = "att-" + legacySession;
        }
        if (id == null || !id.matches("(evt|att|assign|urgent|grade|mat)-[0-9a-fA-F-]{36}")) return null;
        if (NotificationNavigation.uuidOrNull(id.substring(id.indexOf('-') + 1)) == null) return null;

        Bundle request = new Bundle();
        request.putString(NOTIFICATION_ID, id);
        request.putString(OWNER_ID, intent.getStringExtra(OWNER_ID));
        return request;
    }
}
