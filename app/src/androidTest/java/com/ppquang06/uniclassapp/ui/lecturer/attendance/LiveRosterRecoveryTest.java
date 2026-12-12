package com.ppquang06.uniclassapp.ui.lecturer.attendance;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.ppquang06.uniclassapp.LoginActivity;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.StompWebSocketClient;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.databinding.FragmentLecturerAttendanceLiveBinding;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceNavigation;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class LiveRosterRecoveryTest {
    public static class OfflineFragment extends LecturerAttendanceLiveFragment {
        final CountDownLatch threeRefreshes = new CountDownLatch(3);
        final CountDownLatch secondConnection = new CountDownLatch(2);
        boolean rejectUpgrade;
        Instant end = Instant.now().plusSeconds(300);

        @Override public void onCreate(Bundle state) {
            super.onCreate(state);
            AttendanceViewModel model = new ViewModelProvider(this, new ViewModelProvider.Factory() {
                @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> type) {
                    return type.cast(new AttendanceViewModel(requireActivity().getApplication(), null) {
                        @Override public void loadLiveSession(String id) { threeRefreshes.countDown(); }
                    });
                }
            }).get(AttendanceViewModel.class);
            model.acceptSnapshot("demo", new LiveAttendanceSessionResponse() {
                @Override public String getSessionId() { return "demo"; }
                @Override public String getStatus() { return "OPEN"; }
                @Override public String getScheduledEndAt() { return end.toString(); }
            }, true);
        }

        @Override StompWebSocketClient createStompClient() {
            return new StompWebSocketClient() {
                @Override public void connect(String url, String token, StompListener listener) {
                    secondConnection.countDown();
                    if (rejectUpgrade) {
                        new Handler(Looper.getMainLooper()).post(() -> listener.onDisconnected());
                    }
                }
            };
        }
    }

    private OfflineFragment show(ActivityScenario<LoginActivity> host, boolean rejectUpgrade) {
        OfflineFragment fragment = new OfflineFragment();
        fragment.rejectUpgrade = rejectUpgrade;
        Bundle args = new Bundle();
        args.putString(AttendanceNavigation.SESSION_ID, "demo");
        fragment.setArguments(args);
        host.onActivity(activity -> activity.getSupportFragmentManager().beginTransaction()
                .replace(android.R.id.content, fragment).commitNow());
        return fragment;
    }

    @Test public void expiredSnapshotIsReadOnlyAsSoonAsScreenRestartsOffline() {
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            OfflineFragment fragment = show(host, false);
            host.onActivity(a -> assertEquals(View.VISIBLE,
                    fragment.requireView().findViewById(R.id.btnCloseSessionLive).getVisibility()));
            host.moveToState(Lifecycle.State.CREATED);
            host.onActivity(a -> fragment.end = Instant.now().minusSeconds(1));
            host.moveToState(Lifecycle.State.RESUMED);
            host.onActivity(a -> {
                View view = fragment.requireView();
                assertEquals(View.GONE, view.findViewById(R.id.btnCloseSessionLive).getVisibility());
                assertEquals(a.getString(R.string.attendance_finalizing),
                        ((TextView) view.findViewById(R.id.tvLiveSessionStatus)).getText().toString());
            });
        }
    }

    @Test public void rosterKeepsRefreshingThroughRepeatedFailedUpgrades() throws InterruptedException {
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            OfflineFragment fragment = show(host, true);
            assertTrue("Expected initial fetch and two fallback polls",
                    fragment.threeRefreshes.await(14, TimeUnit.SECONDS));
            assertEquals(0, fragment.secondConnection.getCount());
        }
    }

    @Test public void silentStompHandshakeGetsANewConnection() throws InterruptedException {
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            OfflineFragment fragment = show(host, false);
            assertTrue("Expected a new socket after the handshake deadline",
                    fragment.secondConnection.await(20, TimeUnit.SECONDS));
            assertEquals(0, fragment.threeRefreshes.getCount());
        }
    }

    @Test public void shortWindowKeepsRosterAndCloseActionReachable() {
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            host.onActivity(activity -> {
                FragmentLecturerAttendanceLiveBinding ui = FragmentLecturerAttendanceLiveBinding
                        .inflate(activity.getLayoutInflater());
                ui.btnRetryLive.setVisibility(View.VISIBLE);
                ui.btnCloseSessionLive.setVisibility(View.VISIBLE);
                View root = ui.getRoot();
                float density = activity.getResources().getDisplayMetrics().density;
                root.measure(View.MeasureSpec.makeMeasureSpec((int)(640 * density), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec((int)(240 * density), View.MeasureSpec.EXACTLY));
                root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
                assertTrue("Roster needs space for a touch target", ui.rvLiveAttendees.getHeight() >= 48 * density);
                assertTrue("Close action must fit within the window", ui.btnCloseSessionLive.getBottom() <= root.getHeight());
            });
        }
    }
}
