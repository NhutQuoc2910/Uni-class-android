package com.ppquang06.uniclassapp.ui.common.notifications;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.UiAutomation;
import android.service.notification.StatusBarNotification;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import androidx.viewpager2.widget.ViewPager2;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.IdRes;
import androidx.fragment.app.FragmentActivity;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.gson.Gson;
import com.ppquang06.uniclassapp.MainActivity;
import com.ppquang06.uniclassapp.NotificationEntryActivity;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.ui.lecturer.LecturerMainActivity;
import com.ppquang06.uniclassapp.ui.student.StudentMainActivity;
import com.ppquang06.uniclassapp.utils.SessionManager;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

@RunWith(AndroidJUnit4.class)
public class NotificationNavigationDeviceTest {
    private static final String ACCOUNT_ID = "12345678-1234-1234-1234-123456789abc";
    private static final String CLASS_ID = "23456789-2345-2345-2345-23456789abcd";
    private static final String ASSIGNMENT_ID = "34567890-3456-3456-3456-34567890abcd";
    private static final String NOTIFICATION_ID = "evt-45678901-4567-4567-4567-45678901abcd";
    private static final String TITLE = "Bài tập thiết kế";
    private static final int MATCHING_MATERIAL_POSITION = 20;
    private final Context context = ApplicationProvider.getApplicationContext();
    private final AtomicBoolean unreadOnServer = new AtomicBoolean(true);
    private final AtomicInteger notificationRequests = new AtomicInteger();
    private volatile CountDownLatch releaseClassRefresh;
    private final CountDownLatch classRefreshStarted = new CountDownLatch(1);
    private Field retrofitField;
    private Retrofit previousRetrofit;
    private Field userApiField;
    private UserClassApiService previousUserApi;

    @After
    public void restoreFixture() throws IllegalAccessException {
        SessionManager.getInstance(context).clearSession();
        if (retrofitField != null) retrofitField.set(null, previousRetrofit);
        if (userApiField != null) userApiField.set(null, previousUserApi);
    }

    @Test
    public void tappingAStudentNotificationOpensTheAssignment() throws Exception {
        prepare(false, "ASSIGNMENT");
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            host.onActivity(activity -> activity.switchToTab(R.id.nav_student_notifications));
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
            awaitNotificationRow();
            assertEquals(ASSIGNMENT_ID, awaitDestination(host, R.id.nav_host_student, R.id.nav_student_assignment_detail)
                    .getArguments().getString("assignmentId"));
        }
    }

    @Test
    public void studentSystemNotificationOpensOnceAcrossRecreationAndBack() throws Exception {
        prepare(false, "ASSIGNMENT");
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(
                systemIntent(StudentMainActivity.class, ACCOUNT_ID))) {
            assertEquals(ASSIGNMENT_ID, awaitDestination(host, R.id.nav_host_student, R.id.nav_student_assignment_detail)
                    .getArguments().getString("assignmentId"));
            host.recreate();
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_assignment_detail);
            host.onActivity(activity -> {
                NavHostFragment nav = (NavHostFragment) activity.getSupportFragmentManager()
                        .findFragmentById(R.id.nav_host_student);
                assertTrue(nav.getNavController().popBackStack());
            });
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
        }
    }

    @Test
    public void lecturerSystemNotificationOpensTheSubmissionList() throws Exception {
        prepare(true, "SUBMISSION");
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(
                systemIntent(LecturerMainActivity.class, ACCOUNT_ID))) {
            assertEquals(ASSIGNMENT_ID, awaitDestination(host, R.id.nav_host_lecturer,
                    R.id.nav_lecturer_assignment_submissions).getArguments().getString("assignmentId"));
        }
    }

    @Test
    public void aSystemNotificationFromAnotherAccountStaysOnTheList() throws Exception {
        prepare(false, "ASSIGNMENT");
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(
                systemIntent(StudentMainActivity.class, "56789012-5678-5678-5678-56789012abcd"))) {
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
            waitFor(() -> notificationRequests.get() > 0);
            awaitText(TITLE);
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
        }
    }

    @Test
    public void openingAnUnavailableSystemNotificationUpdatesTheStudentUnreadCount() throws Exception {
        prepare(false, null);
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            host.onActivity(activity -> activity.switchToTab(R.id.nav_student_notifications));
            awaitUnreadCount("1");
            host.onActivity(activity -> {
                NavHostFragment nav = (NavHostFragment) activity.getSupportFragmentManager()
                        .findFragmentById(R.id.nav_host_student);
                SystemNotificationNavigation.handleIntent(nav.getNavController(), false,
                        systemIntent(StudentMainActivity.class, ACCOUNT_ID));
            });
            awaitUnreadCount("0");
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
        }
    }

    @Test
    public void openingAnUnavailableSystemNotificationUpdatesTheLecturerUnreadCount() throws Exception {
        prepare(true, null);
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(
                systemIntent(LecturerMainActivity.class, ACCOUNT_ID))) {
            awaitDestination(host, R.id.nav_host_lecturer, R.id.nav_lecturer_notifications);
            awaitText(TITLE);
            awaitUnreadCount("0");
        }
    }

    @Test
    public void aMaterialRemovedAfterRecreationIsReportedUnavailable() throws Exception {
        assertRemovedClassItemIsReported("MATERIAL");
    }

    @Test
    public void anAnnouncementRemovedAfterRecreationIsReportedUnavailable() throws Exception {
        assertRemovedClassItemIsReported("ANNOUNCEMENT");
    }

    private void assertRemovedClassItemIsReported(String type) throws Exception {
        prepare(false, type);
        CountDownLatch refresh = new CountDownLatch(1);
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            host.onActivity(activity -> activity.switchToTab(R.id.nav_student_notifications));
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
            awaitNotificationRow();
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_class_detail);
            if ("MATERIAL".equals(type)) awaitMaterialPosition(MATCHING_MATERIAL_POSITION);
            else awaitText("Thông báo cũ");

            releaseClassRefresh = refresh;
            host.recreate();
            assertTrue("Class detail did not reload", classRefreshStarted.await(5, TimeUnit.SECONDS));
            String unavailable = context.getString(R.string.notification_target_unavailable);
            UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
            AccessibilityEvent event = ui.executeAndWaitForEvent(refresh::countDown, candidate -> {
                if (candidate.getEventType() != AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) return false;
                for (CharSequence message : candidate.getText()) {
                    if (TextUtils.equals(unavailable, message)) return true;
                }
                return false;
            }, 5000);
            event.recycle();
        } finally {
            refresh.countDown();
        }
    }

    @Test
    public void systemNotificationAndLauncherUseSeparateEntryPoints() throws Exception {
        assertTrue(context.getPackageManager()
                .getActivityInfo(new ComponentName(context, MainActivity.class), 0).exported);
        assertFalse(context.getPackageManager()
                .getActivityInfo(new ComponentName(context, NotificationEntryActivity.class), 0).exported);
    }

    @Test
    public void tappingThePostedNotificationFollowsTheAppEntryPoint() throws Exception {
        String postedId = "evt-" + UUID.randomUUID();
        prepare(false, "ASSIGNMENT", postedId);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            AtomicReference<PendingIntent> tap = new AtomicReference<>();
            waitFor(() -> {
                for (StatusBarNotification notification : manager.getActiveNotifications()) {
                    if (postedId.equals(notification.getTag())) {
                        tap.set(notification.getNotification().contentIntent);
                        break;
                    }
                }
                return tap.get() != null;
            });
            tap.get().send();
            awaitText("Bài chi tiết");
        } finally {
            manager.cancel(postedId, 0);
        }
    }

    @Test
    public void tappingAMaterialSelectsTheClassMaterialsTab() throws Exception {
        prepare(false, "MATERIAL");
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            host.onActivity(activity -> activity.switchToTab(R.id.nav_student_notifications));
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
            awaitNotificationRow();
            assertEquals(CLASS_ID, awaitDestination(host, R.id.nav_host_student, R.id.nav_student_class_detail)
                    .getArguments().getString("classId"));
            awaitMaterialPosition(MATCHING_MATERIAL_POSITION);
        }
    }

    @Test
    public void tappingAScheduleChangeShowsTheMatchingException() throws Exception {
        prepare(false, "SCHEDULE");
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            host.onActivity(activity -> activity.switchToTab(R.id.nav_student_notifications));
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_notifications);
            awaitNotificationRow();
            assertEquals(ASSIGNMENT_ID, awaitDestination(host, R.id.nav_host_student, R.id.nav_student_semester_schedule)
                    .getArguments().getString("scheduleExceptionId"));
            awaitText("Lý do: Dời lịch thực hành");
        }
    }

    @Test
    public void lecturerScheduleWithOpenAttendanceEntersClass() throws Exception {
        prepare(true, null);
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            clickTodayScheduleRow(host);
            assertEquals(CLASS_ID, awaitDestination(host, R.id.nav_host_lecturer, R.id.nav_lecturer_class_detail)
                    .getArguments().getString("classId"));
        }
    }

    @Test
    public void studentAttendanceIsAvailableFromHomeAndClassWithBackNavigation() throws Exception {
        prepare(false, null);
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            host.onActivity(activity -> {
                BottomNavigationView bar = activity.findViewById(R.id.bottom_nav_student);
                assertTrue(bar.getMenu().findItem(R.id.nav_student_attendance) == null);
                assertTrue(activity.findViewById(R.id.metricAttendance).performClick());
            });
            assertTrue(awaitDestination(host, R.id.nav_host_student, R.id.nav_student_attendance)
                    .getArguments().getBoolean("showBack"));
            host.onActivity(activity -> activity.findViewById(R.id.ivBack).performClick());
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_home);
            clickTodayScheduleRow(host);
            assertEquals(CLASS_ID, awaitDestination(host, R.id.nav_host_student, R.id.nav_student_class_detail)
                    .getArguments().getString("classId"));
            host.onActivity(activity -> {
                ViewPager2 pager = activity.findViewById(R.id.viewPager);
                pager.setCurrentItem(3, false);
            });
            waitFor(() -> {
                AtomicBoolean clicked = new AtomicBoolean();
                host.onActivity(activity -> {
                    android.view.View entry = activity.findViewById(R.id.btnClassAttendance);
                    if (entry != null && entry.isShown()) clicked.set(entry.performClick());
                });
                return clicked.get();
            });
            android.os.Bundle attendance = awaitDestination(host, R.id.nav_host_student, R.id.nav_student_attendance)
                    .getArguments();
            assertEquals(CLASS_ID, attendance.getString("classId"));
            assertTrue(attendance.getBoolean("showBack"));
            host.onActivity(activity -> activity.findViewById(R.id.ivBack).performClick());
            awaitDestination(host, R.id.nav_host_student, R.id.nav_student_class_detail);
            host.onActivity(activity -> {
                ViewPager2 pager = activity.findViewById(R.id.viewPager);
                assertEquals(3, pager.getCurrentItem());
            });
        }
    }

    private void clickTodayScheduleRow(ActivityScenario<? extends FragmentActivity> host) {
        waitFor(() -> {
            AtomicBoolean clicked = new AtomicBoolean();
            host.onActivity(activity -> {
                RecyclerView schedule = activity.findViewById(R.id.rvTodaySchedule);
                RecyclerView.ViewHolder first = schedule == null ? null : schedule.findViewHolderForAdapterPosition(0);
                if (first != null) clicked.set(first.itemView.performClick());
            });
            return clicked.get();
        });
    }

    private Intent systemIntent(Class<? extends FragmentActivity> activity, String owner) {
        return new Intent(context, activity)
                .putExtra("notificationId", NOTIFICATION_ID)
                .putExtra("notificationOwnerId", owner);
    }

    private void prepare(boolean lecturer, String type) throws Exception {
        prepare(lecturer, type, NOTIFICATION_ID);
    }

    private void prepare(boolean lecturer, String type, String notificationId) throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .grantRuntimePermission(context.getPackageName(), Manifest.permission.POST_NOTIFICATIONS);
        }
        String profile = "{\"id\":\"" + ACCOUNT_ID + "\",\"fullName\":\"An\",\"role\":\""
                + (lecturer ? "ROLE_LECTURER" : "ROLE_STUDENT") + "\"}";
        String notification = "{\"id\":\"" + notificationId + "\",\"title\":\"" + TITLE
                + "\",\"createdAt\":\"" + Instant.now() + "\","
                + "\"category\":\"GENERAL\""
                + (type == null ? "" : ",\"target\":{\"type\":\"" + type
                + "\",\"classId\":\"" + CLASS_ID + "\",\"itemId\":\"" + ASSIGNMENT_ID + "\"}") + "}";
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            String path = chain.request().url().encodedPath();
            String data;
            if ("/notifications".equals(path)) {
                notificationRequests.incrementAndGet();
                data = "[" + notification.substring(0, notification.length() - 1)
                        + ",\"unread\":" + unreadOnServer.get() + "}]";
            } else if (("/notifications/" + notificationId + "/read").equals(path)
                    && "PATCH".equals(chain.request().method())) {
                if (!"Bearer notification-test-session".equals(chain.request().header("Authorization"))) {
                    throw new java.io.IOException("Expected the captured notification session");
                }
                unreadOnServer.set(Boolean.parseBoolean(chain.request().url().queryParameter("unread")));
                data = "true";
            } else if ("/home/today-schedule".equals(path)) {
                data = "[{\"classId\":\"" + CLASS_ID + "\",\"className\":\"Lớp thử\","
                        + "\"startTime\":\"00:00\",\"endTime\":\"23:59\",\"status\":\"SCHEDULED\","
                        + "\"attendanceSessionId\":\"" + ASSIGNMENT_ID + "\",\"attendanceSessionStatus\":\"OPEN\"}]";
            } else if ("/home/summary".equals(path)) {
                data = "{}";
            } else if ("/users/me".equals(path)) {
                data = profile;
            } else if (("/classes/" + CLASS_ID).equals(path)) {
                CountDownLatch refresh = releaseClassRefresh;
                String classBase = "{\"id\":\"" + CLASS_ID + "\",\"name\":\"Lớp thử\"";
                if (refresh != null) {
                    classRefreshStarted.countDown();
                    try {
                        if (!refresh.await(10, TimeUnit.SECONDS)) throw new java.io.IOException("Class refresh timed out");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new java.io.IOException(interrupted);
                    }
                    data = classBase + ",\"materials\":[],\"announcements\":[]}";
                } else {
                    data = classBase + ",\"materials\":" + materials()
                            + ",\"announcements\":[{\"id\":\"mat-" + ASSIGNMENT_ID
                            + "\",\"title\":\"Thông báo cũ\",\"content\":\"Nội dung cũ\"}]}";
                }
            } else if ("/home/semester-schedule".equals(path)) {
                data = "{\"regularSchedules\":[],\"scheduleExceptions\":[{\"id\":\"" + ASSIGNMENT_ID
                        + "\",\"classId\":\"" + CLASS_ID + "\",\"className\":\"Lớp thử\","
                        + "\"originalDate\":\"2026-12-14\",\"occurrenceDate\":\"2026-12-15\","
                        + "\"exceptionType\":\"MAKEUP\",\"status\":\"ACTIVE\",\"reason\":\"Dời lịch thực hành\"}]}";
            } else if (("/assignments/" + ASSIGNMENT_ID).equals(path)) {
                data = "{\"id\":\"" + ASSIGNMENT_ID + "\",\"title\":\"Bài chi tiết\",\"submitted\":false}";
            } else if (("/assignments/" + ASSIGNMENT_ID + "/submissions").equals(path)) {
                data = "{\"assignmentTitle\":\"Bài chi tiết\",\"submissions\":[]}";
            } else {
                data = "/schedule/today".equals(path) ? "[]" : "{}";
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create("{\"success\":true,\"data\":" + data + "}", MediaType.get("application/json")))
                    .build();
        }).build();
        Retrofit fixture = new Retrofit.Builder().baseUrl("https://notifications.test/")
                .client(client).addConverterFactory(GsonConverterFactory.create()).build();
        retrofitField = ApiClient.class.getDeclaredField("retrofit");
        retrofitField.setAccessible(true);
        previousRetrofit = (Retrofit) retrofitField.get(null);
        retrofitField.set(null, fixture);
        userApiField = ApiClient.class.getDeclaredField("userClassApiService");
        userApiField.setAccessible(true);
        previousUserApi = (UserClassApiService) userApiField.get(null);
        userApiField.set(null, fixture.create(UserClassApiService.class));
        SessionManager.getInstance(context).saveAuth("notification-test-session",
                new Gson().fromJson(profile, UserResponse.class), false);
    }

    private static String materials() {
        StringBuilder rows = new StringBuilder("[");
        for (int i = 0; i <= MATCHING_MATERIAL_POSITION; i++) {
            if (i > 0) rows.append(',');
            String id = i == MATCHING_MATERIAL_POSITION ? ASSIGNMENT_ID
                    : String.format(Locale.ROOT, "90000000-9000-9000-9000-%012d", i);
            rows.append("{\"id\":\"").append(id).append("\",\"title\":\"Tài liệu sâu\",\"fileType\":\"PDF\"}");
        }
        return rows.append(']').toString();
    }

    private static void awaitMaterialPosition(int position) {
        long deadline = SystemClock.uptimeMillis() + 7000;
        while (true) {
            try {
                onView(allOf(withId(R.id.rvTabItems), isDisplayed())).check((view, missing) -> {
                    if (missing != null) throw missing;
                    LinearLayoutManager layout = (LinearLayoutManager) ((RecyclerView) view).getLayoutManager();
                    assertTrue(layout.findFirstVisibleItemPosition() <= position
                            && layout.findLastVisibleItemPosition() >= position);
                });
                return;
            } catch (androidx.test.espresso.NoMatchingViewException | AssertionError missing) {
                if (SystemClock.uptimeMillis() >= deadline) throw missing;
                SystemClock.sleep(50);
            }
        }
    }

    private static void awaitUnreadCount(String count) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (true) {
            try {
                onView(withId(R.id.tvNotifUnreadCount)).check(matches(withText(count)));
                return;
            } catch (androidx.test.espresso.NoMatchingViewException | AssertionError mismatch) {
                if (SystemClock.uptimeMillis() >= deadline) throw mismatch;
                SystemClock.sleep(50);
            }
        }
    }

    private static void awaitText(String text) {
        long deadline = SystemClock.uptimeMillis() + 7000;
        while (true) {
            try {
                onView(withText(text)).check(matches(isDisplayed()));
                return;
            } catch (androidx.test.espresso.NoMatchingViewException | AssertionError missing) {
                if (SystemClock.uptimeMillis() >= deadline) throw missing;
                SystemClock.sleep(50);
            }
        }
    }

    private void awaitNotificationRow() {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (true) {
            try {
                onView(withText(TITLE)).check((title, missing) -> {
                    if (missing != null) throw missing;
                    android.view.View row = title;
                    while (row.getParent() instanceof android.view.View
                            && !(row.getParent() instanceof RecyclerView)) {
                        row = (android.view.View) row.getParent();
                    }
                    assertTrue(row.performClick());
                });
                return;
            } catch (androidx.test.espresso.NoMatchingViewException missing) {
                if (SystemClock.uptimeMillis() >= deadline) throw missing;
                SystemClock.sleep(50);
            }
        }
    }

    private static <A extends FragmentActivity> NavBackStackEntry awaitDestination(
            ActivityScenario<A> host, @IdRes int hostId, @IdRes int destination) {
        AtomicReference<NavBackStackEntry> entry = new AtomicReference<>();
        waitFor(() -> {
            host.onActivity(activity -> {
                NavHostFragment nav = (NavHostFragment) activity.getSupportFragmentManager().findFragmentById(hostId);
                entry.set(nav.getNavController().getCurrentBackStackEntry());
            });
            return entry.get() != null && entry.get().getDestination().getId() == destination;
        });
        return entry.get();
    }

    private static void waitFor(Check check) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (!check.passed()) {
            assertTrue("Timed out waiting for navigation or network", SystemClock.uptimeMillis() < deadline);
            SystemClock.sleep(50);
        }
    }

    private interface Check {
        boolean passed();
    }
}
