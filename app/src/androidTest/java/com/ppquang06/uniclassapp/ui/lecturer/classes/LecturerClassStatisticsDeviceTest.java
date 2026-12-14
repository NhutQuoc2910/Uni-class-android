package com.ppquang06.uniclassapp.ui.lecturer.classes;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.ui.lecturer.LecturerMainActivity;
import com.ppquang06.uniclassapp.utils.SessionManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LecturerClassStatisticsDeviceTest {
    private static final String CLASS_NAME = "Phương pháp phát triển ứng dụng di động và trải nghiệm người dùng";
    private static final String STUDENT_NAME = "Nguyễn Hoàng Minh Phương Thanh Huyền";
    private static final String PROFILE = "{\"id\":\"12345678-1234-1234-1234-123456789abc\","
            + "\"fullName\":\"Giảng viên thử\",\"role\":\"ROLE_LECTURER\"}";
    private static final String STATS = "{\"className\":\"" + CLASS_NAME + "\","
            + "\"classCode\":\"NT118.Q11\",\"semester\":\"HK1 2026–2027\",\"enrolledCount\":20,"
            + "\"attendanceRate\":80,\"attendanceSummary\":{\"rate\":57.1,\"plannedLessonCount\":10,"
            + "\"completedLessonCount\":7,\"closedSessionCount\":5,\"presentCount\":80,\"expectedCount\":140},"
            + "\"warningStudents\":[{\"fullName\":\"" + STUDENT_NAME + "\",\"studentCode\":\"SV2600001\","
            + "\"absentSessions\":7,\"attendanceSummary\":{\"recordedAbsentCount\":3,\"plannedExpectedCount\":10}}],"
            + "\"scoredCount\":2,\"averageScore\":7.8,\"scoreDistribution\":["
            + "{\"label\":\"0-2\",\"count\":0,\"percentage\":0},{\"label\":\"2-4\",\"count\":0,\"percentage\":0},"
            + "{\"label\":\"4-6\",\"count\":0,\"percentage\":0},{\"label\":\"6-8\",\"count\":1,\"percentage\":50},"
            + "{\"label\":\"8-9\",\"count\":1,\"percentage\":50},{\"label\":\"9-10\",\"count\":0,\"percentage\":0}]}";

    private final Context context = ApplicationProvider.getApplicationContext();
    private final AtomicBoolean unavailable = new AtomicBoolean(false);
    private final AtomicReference<String> statistics = new AtomicReference<>(STATS);
    private final AtomicReference<CountDownLatch> pendingRefresh = new AtomicReference<>();
    private Field retrofitField;
    private Retrofit previousRetrofit;
    private Field userApiField;
    private UserClassApiService previousUserApi;

    @Before public void installFixture() throws Exception {
        var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            var request = chain.request();
            String path = request.url().encodedPath();
            String data = "{}";
            int status = 200;
            if ("/users/me".equals(path)) data = PROFILE;
            else if ("/notifications".equals(path) || "/home/today-schedule".equals(path)) data = "[]";
            else if ("/classes/statistics-test/statistics".equals(path)) {
                CountDownLatch refresh = pendingRefresh.get();
                if (refresh != null) {
                    try {
                        if (!refresh.await(10, TimeUnit.SECONDS)) throw new IOException("Test refresh timed out");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException(interrupted);
                    }
                }
                if (unavailable.get()) status = 503;
                else data = statistics.get();
            }
            String json = status == 200 ? "{\"success\":true,\"data\":" + data + "}"
                    : "{\"success\":false,\"message\":\"Máy chủ đang bận.\"}";
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(status).message(status == 200 ? "OK" : "Unavailable")
                    .body(ResponseBody.create(MediaType.get("application/json"), json)).build();
        }).build();
        Retrofit fixture = new Retrofit.Builder().baseUrl("https://statistics.test/")
                .client(client).addConverterFactory(GsonConverterFactory.create()).build();
        retrofitField = ApiClient.class.getDeclaredField("retrofit");
        retrofitField.setAccessible(true);
        previousRetrofit = (Retrofit) retrofitField.get(null);
        retrofitField.set(null, fixture);
        userApiField = ApiClient.class.getDeclaredField("userClassApiService");
        userApiField.setAccessible(true);
        previousUserApi = (UserClassApiService) userApiField.get(null);
        userApiField.set(null, fixture.create(UserClassApiService.class));
        SessionManager.getInstance(context).saveAuth("statistics-test-token",
                new Gson().fromJson(PROFILE, UserResponse.class), false);
    }

    @After public void restoreFixture() throws Exception {
        SessionManager.getInstance(context).clearSession();
        if (retrofitField != null) retrofitField.set(null, previousRetrofit);
        if (userApiField != null) userApiField.set(null, previousUserApi);
    }

    @Test public void showsCompletedLessonRateSeparateFromProgressWarningsAndScores() {
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            openStatistics(host);
            awaitText(host, R.id.tvOverallAttendanceRate, "57,1%");
            awaitText(host, R.id.tvAttendanceRatio, "80/140 lượt có mặt trong các buổi đã học");
            awaitText(host, R.id.tvClosedSessionProgress, "5/10");
            awaitText(host, R.id.tvWarningStudentName, STUDENT_NAME);
            awaitText(host, R.id.tvWarningStudentAbsence, "Vắng 3/10 buổi · 30%");
            awaitText(host, R.id.tvAverageScore, "Trung bình 7,8 điểm");
            host.onActivity(activity -> {
                assertEquals(6, ((ViewGroup) activity.findViewById(R.id.layoutScoreDistribution)).getChildCount());
                for (int heading : new int[]{R.id.tvStatsAttendanceHeading, R.id.tvStatsWarningHeading, R.id.tvStatsScoresHeading}) {
                    assertTrue(ViewCompat.isAccessibilityHeading(activity.findViewById(heading)));
                }
                View back = activity.findViewById(R.id.ivBack);
                assertTrue(back.getWidth() >= Math.round(context.getResources().getDisplayMetrics().density * 48));
            });
        }
    }

    @Test public void aRecreatedViewShowsThePreviousSnapshotWhileRefreshing() {
        CountDownLatch release = new CountDownLatch(1);
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            openStatistics(host);
            awaitText(host, R.id.tvOverallAttendanceRate, "57,1%");
            pendingRefresh.set(release);
            host.onActivity(activity -> {
                var navigation = (NavHostFragment) activity.getSupportFragmentManager().findFragmentById(R.id.nav_host_lecturer);
                var current = navigation.getChildFragmentManager().getPrimaryNavigationFragment();
                new ViewModelProvider(current).get(LecturerManagementViewModel.class).loadClassStatistics("statistics-test");
            });
            host.recreate();
            awaitText(host, R.id.tvAttendanceRatio, "80/140 lượt có mặt trong các buổi đã học");
            host.onActivity(activity -> {
                SwipeRefreshLayout refresh = activity.findViewById(R.id.swipeRefreshStats);
                assertTrue(refresh.isRefreshing());
            });
            statistics.set(STATS.replace("57.1", "50.0").replace("\"presentCount\":80", "\"presentCount\":70"));
            release.countDown();
            awaitText(host, R.id.tvOverallAttendanceRate, "50%");
            awaitText(host, R.id.tvAttendanceRatio, "70/140 lượt có mặt trong các buổi đã học");
        } finally {
            release.countDown();
        }
    }

    @Test public void retryRecoversFromTheFirstErrorAndDistinguishesAnEmptyClass() {
        unavailable.set(true);
        statistics.set("{\"className\":\"" + CLASS_NAME + "\",\"attendanceSummary\":{"
                + "\"rate\":null,\"plannedLessonCount\":0,\"closedSessionCount\":0,\"completedLessonCount\":0},\"scoredCount\":0}");
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            openStatistics(host);
            awaitText(host, R.id.tvStatsMessage, "Máy chủ đang bận.");
            unavailable.set(false);
            host.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.statsCards).getVisibility());
                assertTrue(activity.findViewById(R.id.btnRetryStats).performClick());
            });
            awaitText(host, R.id.tvOverallAttendanceRate, "—");
            awaitText(host, R.id.tvNoWarningStudents, "Chưa xác định tổng số buổi theo lịch.");
            awaitText(host, R.id.tvStatsScoresEmpty, "Chưa có điểm đã công bố.");
            host.onActivity(activity -> assertEquals(View.GONE,
                    activity.findViewById(R.id.cardStatsMessage).getVisibility()));
        }
    }

    private static void openStatistics(ActivityScenario<LecturerMainActivity> host) {
        host.onActivity(activity -> {
            var navigation = (NavHostFragment) activity.getSupportFragmentManager().findFragmentById(R.id.nav_host_lecturer);
            Bundle args = new Bundle();
            args.putString("classId", "statistics-test");
            args.putString("className", CLASS_NAME);
            navigation.getNavController().navigate(R.id.nav_lecturer_class_statistics, args);
        });
    }

    private static void awaitText(ActivityScenario<LecturerMainActivity> host, int id, String expected) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        AtomicReference<String> text = new AtomicReference<>();
        do {
            host.onActivity(activity -> {
                TextView view = activity.findViewById(id);
                text.set(view == null ? null : view.getText().toString());
            });
            if (expected.equals(text.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        assertEquals(expected, text.get());
    }
}
