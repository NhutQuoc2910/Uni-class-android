package com.ppquang06.uniclassapp.ui.common.profile;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isClickable;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withResourceName;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.Manifest;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.gson.Gson;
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

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

@RunWith(AndroidJUnit4.class)
public class AcademicProfileCardTest {
    private Field retrofitField;
    private Retrofit previousRetrofit;
    private Field userApiField;
    private UserClassApiService previousUserApi;

    @After
    public void endFixtureSession() throws IllegalAccessException {
        SessionManager.getInstance(ApplicationProvider.getApplicationContext()).clearSession();
        if (retrofitField != null) retrofitField.set(null, previousRetrofit);
        if (userApiField != null) {
            userApiField.set(null, previousUserApi);
        }
    }

    @Test
    public void studentReadsAndCopiesDetailsOnMainCard() throws ReflectiveOperationException {
        try (ActivityScenario<StudentMainActivity> host = startStudentProfile()) {
            onView(withId(R.id.tvAcademicUnit)).check(matches(withText("Khoa học máy tính chương trình tài năng")));
            onView(withId(R.id.tvFaculty)).check(matches(withText("Khoa học máy tính")));
            onView(withId(R.id.tvEducationType)).check(matches(withText("Đại học tài năng")));
            onView(withId(R.id.btnCopyAcademicCode)).check(matches(withText("MSSV: SV2610041"))).perform(click());
            host.onActivity(activity -> assertCopiedCode(activity, "SV2610041"));
            onView(withId(R.id.cardDigitalStudentId)).check(matches(not(isClickable())));
            onView(withText("Xem thẻ chi tiết")).check(doesNotExist());
        }
    }

    @Test
    public void studentCannotEditEducationProgram() throws ReflectiveOperationException {
        try (ActivityScenario<StudentMainActivity> host = startStudentProfile()) {
            onView(withId(R.id.rowEditProfile)).perform(scrollTo(), click());
            onView(withId(R.id.etFullName)).check(matches(isEnabled()));
            onView(withId(R.id.etPhone)).check(matches(isEnabled()));
            onView(withResourceName("tilEducationProgram")).check(doesNotExist());
            onView(allOf(withText("THÔNG TIN ĐỊNH DANH & HỌC VỤ"), isDisplayed())).check(doesNotExist());
        }
    }

    @Test
    public void lecturerCopiesCodeFromTheSummaryCardWithoutOpeningDetails() throws ReflectiveOperationException {
        try (ActivityScenario<LecturerMainActivity> host = startLecturerProfile()) {
            onView(withId(R.id.tvFaculty)).check(matches(withText("Mạng máy tính và Truyền thông")));
            onView(withId(R.id.btnCopyAcademicCode)).check(matches(withText("MSGV: GV2607000"))).perform(click());
            host.onActivity(activity -> assertCopiedCode(activity, "GV2607000"));
            onView(withId(R.id.cardDigitalLecturerId)).check(matches(not(isClickable())));
            onView(withText("Xem thẻ chi tiết")).check(doesNotExist());
        }
    }

    @Test
    public void lecturerCannotEditRegisteredUnit() throws ReflectiveOperationException {
        try (ActivityScenario<LecturerMainActivity> host = startLecturerProfile()) {
            onView(withId(R.id.rowEditProfile)).perform(scrollTo(), click());
            onView(withId(R.id.etFullName)).check(matches(isEnabled()));
            onView(withResourceName("tilFaculty")).check(doesNotExist());
        }
    }

    private ActivityScenario<LecturerMainActivity> startLecturerProfile() throws ReflectiveOperationException {
        String profile = "{\"fullName\":\"An\",\"role\":\"ROLE_LECTURER\",\"lecturerId\":\"GV2607000\","
                + "\"academicUnitName\":\"Mạng máy tính và Truyền thông\","
                + "\"faculty\":\"Khoa cũ\",\"academicIssueYear\":2026}";
        prepareProfile(profile);
        ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class);
        host.onActivity(activity -> activity.switchToTab(R.id.nav_lecturer_profile));
        return host;
    }

    private ActivityScenario<StudentMainActivity> startStudentProfile() throws ReflectiveOperationException {
        String profile = "{\"fullName\":\"An\",\"role\":\"ROLE_STUDENT\",\"studentId\":\"SV2610041\","
                + "\"academicUnitName\":\"Khoa học máy tính chương trình tài năng\","
                + "\"faculty\":\"Khoa học máy tính\",\"educationProgram\":\"Đại học tài năng\","
                + "\"academicIssueYear\":2026}";
        prepareProfile(profile);
        ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class);
        host.onActivity(activity -> activity.switchToTab(R.id.nav_student_profile));
        return host;
    }

    private void prepareProfile(String profile) throws ReflectiveOperationException {
        Context context = ApplicationProvider.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .grantRuntimePermission(context.getPackageName(), Manifest.permission.POST_NOTIFICATIONS);
        }
        stubUserApi(profile);
        UserResponse user = new Gson().fromJson(profile, UserResponse.class);
        SessionManager.getInstance(context).saveAuth("card-test-session", user, false);
    }

    private void stubUserApi(String profile) throws ReflectiveOperationException {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            boolean profileRequest = "/users/me".equals(chain.request().url().encodedPath());
            String body = profileRequest ? "{\"success\":true,\"data\":" + profile + "}" : "{}";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(profileRequest ? 200 : 503).message(profileRequest ? "OK" : "Unavailable in fixture")
                    .body(ResponseBody.create(body, MediaType.get("application/json")))
                    .build();
        }).build();
        Retrofit fixture = new Retrofit.Builder().baseUrl("https://profile.test/")
                .client(client).addConverterFactory(GsonConverterFactory.create()).build();
        retrofitField = ApiClient.class.getDeclaredField("retrofit");
        retrofitField.setAccessible(true);
        previousRetrofit = (Retrofit) retrofitField.get(null);
        retrofitField.set(null, fixture);
        userApiField = ApiClient.class.getDeclaredField("userClassApiService");
        userApiField.setAccessible(true);
        previousUserApi = (UserClassApiService) userApiField.get(null);
        userApiField.set(null, fixture.create(UserClassApiService.class));
    }

    private void assertCopiedCode(Context context, String code) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        assertNotNull(clipboard.getPrimaryClip());
        assertEquals(code, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
    }
}
