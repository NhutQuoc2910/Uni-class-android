package com.ppquang06.uniclassapp.ui.common.profile;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isClickable;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withResourceName;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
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
import com.ppquang06.uniclassapp.LoginActivity;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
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
    private Field userApiField;
    private UserClassApiService previousUserApi;

    @After
    public void endFixtureSession() throws IllegalAccessException {
        SessionManager.getInstance(ApplicationProvider.getApplicationContext()).clearSession();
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
            onView(withText(R.string.profile_view_card)).check(doesNotExist());
        }
    }

    @Test
    public void studentCannotEditEducationProgram() throws ReflectiveOperationException {
        try (ActivityScenario<StudentMainActivity> host = startStudentProfile()) {
            onView(withId(R.id.rowEditProfile)).perform(scrollTo(), click());
            onView(withId(R.id.etFullName)).check(matches(isEnabled()));
            onView(withId(R.id.etPhone)).check(matches(isEnabled()));
            onView(withResourceName("tilEducationProgram")).check(doesNotExist());
        }
    }

    @Test
    public void lecturerCopiesIssuedCodeAndSeesIssuingAndCurrentUnits() {
        String code = "GV2607000";
        String unit = "Mạng máy tính và Truyền thông";
        String faculty = "Khoa học máy tính";
        UserResponse user = new Gson().fromJson(
                "{\"fullName\":\"An\",\"lecturerId\":\"" + code + "\",\"academicUnitName\":\""
                        + unit + "\",\"faculty\":\"" + faculty + "\",\"academicIssueYear\":2026}",
                UserResponse.class);
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            host.onActivity(activity -> {
                SessionManager.getInstance(activity).saveAuth("card-test-session", user, false);
                DigitalIdCardBottomSheetDialogFragment.newInstance(true)
                        .showNow(activity.getSupportFragmentManager(), "card");
            });
            onView(withId(R.id.tvCardFullName)).check(matches(withText("An")));
            onView(withId(R.id.tvCardRoleBadge)).check(matches(withText(R.string.role_badge_lecturer)));
            onView(withId(R.id.tvCardField1)).check(matches(withText(unit)));
            onView(withId(R.id.tvCardField2)).check(matches(withText(faculty)));
            onView(withId(R.id.tvCardIdNumber)).check(matches(withText("MSGV: " + code))).perform(click());
            host.onActivity(activity -> assertCopiedCode(activity, code));
        }
    }

    private ActivityScenario<StudentMainActivity> startStudentProfile() throws ReflectiveOperationException {
        Context context = ApplicationProvider.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .grantRuntimePermission(context.getPackageName(), Manifest.permission.POST_NOTIFICATIONS);
        }
        String profile = "{\"fullName\":\"An\",\"role\":\"ROLE_STUDENT\",\"studentId\":\"SV2610041\","
                + "\"academicUnitName\":\"Khoa học máy tính chương trình tài năng\","
                + "\"faculty\":\"Khoa học máy tính\",\"educationProgram\":\"Đại học tài năng\","
                + "\"academicIssueYear\":2026}";
        stubUserApi(profile);
        UserResponse student = new Gson().fromJson(profile, UserResponse.class);
        SessionManager.getInstance(context).saveAuth("card-test-session", student, false);
        ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class);
        host.onActivity(activity -> activity.switchToTab(R.id.nav_student_profile));
        return host;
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
        UserClassApiService fixture = new Retrofit.Builder().baseUrl("https://profile.test/")
                .client(client).addConverterFactory(GsonConverterFactory.create()).build()
                .create(UserClassApiService.class);
        userApiField = ApiClient.class.getDeclaredField("userClassApiService");
        userApiField.setAccessible(true);
        previousUserApi = (UserClassApiService) userApiField.get(null);
        userApiField.set(null, fixture);
    }

    private void assertCopiedCode(Context context, String code) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        assertNotNull(clipboard.getPrimaryClip());
        assertEquals(code, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
    }
}
