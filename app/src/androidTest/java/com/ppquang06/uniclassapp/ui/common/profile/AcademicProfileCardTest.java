package com.ppquang06.uniclassapp.ui.common.profile;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.ClipboardManager;
import android.content.Context;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.LoginActivity;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.utils.SessionManager;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AcademicProfileCardTest {
    @After
    public void endFixtureSession() {
        SessionManager.getInstance(ApplicationProvider.getApplicationContext()).clearSession();
    }

    @Test
    public void studentCopiesIssuedCodeAndSeesProgramAndFaculty() {
        verifyCard(false, "SV2603041", "Công nghệ thông tin Việt - Nhật", "Công nghệ thông tin");
    }

    @Test
    public void lecturerCopiesIssuedCodeAndSeesIssuingAndCurrentUnits() {
        verifyCard(true, "GV2607000", "Mạng máy tính và Truyền thông", "Khoa học máy tính");
    }

    private void verifyCard(boolean lecturer, String code, String unit, String faculty) {
        String idKey = lecturer ? "lecturerId" : "studentId";
        UserResponse user = new Gson().fromJson(
                "{\"fullName\":\"An\",\"" + idKey + "\":\"" + code + "\",\"academicUnitName\":\""
                        + unit + "\",\"faculty\":\"" + faculty + "\",\"academicIssueYear\":2026}",
                UserResponse.class);
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            host.onActivity(activity -> {
                SessionManager.getInstance(activity).saveAuth("card-test-session", user, false);
                DigitalIdCardBottomSheetDialogFragment.newInstance(lecturer)
                        .showNow(activity.getSupportFragmentManager(), "card");
            });
            onView(withId(R.id.tvCardFullName)).check(matches(withText("An")));
            onView(withId(R.id.tvCardRoleBadge)).check(matches(withText(
                    lecturer ? R.string.role_badge_lecturer : R.string.role_badge_student)));
            onView(withId(R.id.tvCardField1)).check(matches(withText(unit)));
            onView(withId(R.id.tvCardField2)).check(matches(withText(faculty)));
            onView(withId(R.id.tvCardIdNumber)).check(matches(withText(
                    (lecturer ? "MSGV: " : "MSSV: ") + code))).perform(click());
            host.onActivity(activity -> {
                ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                assertNotNull(clipboard.getPrimaryClip());
                assertEquals(code, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
            });
        }
    }
}
