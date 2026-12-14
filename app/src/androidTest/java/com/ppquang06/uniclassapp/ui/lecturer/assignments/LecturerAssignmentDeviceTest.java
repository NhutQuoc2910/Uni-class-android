package com.ppquang06.uniclassapp.ui.lecturer.assignments;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.ui.lecturer.LecturerMainActivity;
import com.ppquang06.uniclassapp.utils.SessionManager;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

@RunWith(AndroidJUnit4.class)
public class LecturerAssignmentDeviceTest {
    private static final String FILE_PATH = "/api/v1/storage/files/assignments/test-file.pdf";
    private static final String STUDENT = "Nguyễn Hoàng Minh Phương";
    private static final String FIRST_SUBMISSION = "{\"studentId\":\"student1\",\"studentName\":\"" + STUDENT
            + "\",\"studentCode\":\"SV2602000\",\"submitted\":true,\"late\":false,"
            + "\"submittedAt\":\"2026-12-14T15:15:00Z\",\"fileUrl\":\"" + FILE_PATH + "\"}";
    private static final String SECOND_SUBMISSION = "{\"studentId\":\"student2\",\"studentName\":\"Nguyễn Văn An\"}";
    private final AtomicInteger submissionsRead = new AtomicInteger();
    private final ArrayBlockingQueue<String> draftRequests = new ArrayBlockingQueue<>(3);
    private final Context context = ApplicationProvider.getApplicationContext();
    private final ArrayBlockingQueue<String> creationRequests = new ArrayBlockingQueue<>(1);
    private Field retrofitField;
    private Retrofit previousRetrofit;
    private Field userApiField;
    private UserClassApiService previousUserApi;

    @Before
    public void useLocalApiFixture() throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .grantRuntimePermission(context.getPackageName(), Manifest.permission.POST_NOTIFICATIONS);
        }

        String profile = "{\"id\":\"12345678-1234-1234-1234-123456789abc\","
                + "\"fullName\":\"Giảng viên thử\",\"role\":\"ROLE_LECTURER\"}";
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            var request = chain.request();
            String data = "{}";
            switch (request.url().encodedPath()) {
                case "/users/me":
                    data = profile;
                    break;
                case "/assignments/test-assignment/submissions":
                    int version = submissionsRead.incrementAndGet();
                    String review = FIRST_SUBMISSION.substring(0, FIRST_SUBMISSION.length() - 1)
                            + ",\"submissionVersion\":\"submission-" + version + "\",\"draftVersion\":\"draft-" + version + "\"}";
                    data = "{\"deadline\":\"2026-12-14T16:59:00Z\",\"totalStudents\":2,\"submittedCount\":1,"
                            + "\"draftActionsSupported\":true,\"onTimeCount\":1,\"submissions\":["
                            + review + "," + SECOND_SUBMISSION + "]}";
                    break;
                case "/assignments/test-assignment/submissions/student1/grade":
                    Buffer grade = new Buffer();
                    request.body().writeTo(grade);
                    draftRequests.offer(grade.readUtf8());
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                            .code(409).message("Conflict")
                            .body(ResponseBody.create(MediaType.get("application/json"),
                                    "{\"success\":false,\"message\":\"Phiên bản đã thay đổi\"}"))
                            .build();
                case "/storage/upload":
                    data = "{\"fileUrl\":\"" + FILE_PATH + "\",\"fileName\":\"de-bai.pdf\"}";
                    break;
                case "/classes/test-class/assignments":
                    Buffer body = new Buffer();
                    request.body().writeTo(body);
                    creationRequests.offer(body.readUtf8());
                    break;
                default:
                    break;
            }
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK")
                    .body(ResponseBody.create(MediaType.get("application/json"),
                            "{\"success\":true,\"code\":1000,\"data\":" + data + "}"))
                    .build();
        }).build();
        Retrofit retrofit = new Retrofit.Builder().baseUrl("https://assignment-test.invalid/")
                .client(client).addConverterFactory(GsonConverterFactory.create()).build();
        retrofitField = ApiClient.class.getDeclaredField("retrofit");
        retrofitField.setAccessible(true);
        previousRetrofit = (Retrofit) retrofitField.get(null);
        retrofitField.set(null, retrofit);
        userApiField = ApiClient.class.getDeclaredField("userClassApiService");
        userApiField.setAccessible(true);
        previousUserApi = (UserClassApiService) userApiField.get(null);
        userApiField.set(null, retrofit.create(UserClassApiService.class));
        SessionManager.getInstance(context).saveAuth("test-token", new Gson().fromJson(profile, UserResponse.class), false);
    }

    @After
    public void restoreSession() throws Exception {
        SessionManager.getInstance(context).clearSession();
        if (retrofitField != null) retrofitField.set(null, previousRetrofit);
        if (userApiField != null) userApiField.set(null, previousUserApi);
    }

    @Test
    public void submissionListShowsVietnameseDeadlineAndSubmissionTime() {
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            Bundle args = new Bundle();
            args.putString("assignmentId", "test-assignment");
            host.onActivity(activity -> nav(activity).getNavController()
                    .navigate(R.id.nav_lecturer_assignment_submissions, args));
            awaitText(R.id.tvDueDate, "Hạn nộp: 14/12/2026 · 23:59");
            awaitText(R.id.tvSubmittedAt, "Nộp lúc: 14/12/2026 · 22:15");
            host.onActivity(activity -> {
                TextView time = activity.findViewById(R.id.tvSubmittedAt);
                int lastLine = time.getLineCount() - 1;
                assertEquals("Submission date and time must be readable", 0, time.getLayout().getEllipsisCount(lastLine));
                assertEquals(time.getText().length(), time.getLayout().getLineEnd(lastLine));
            });
        }
    }

    @Test
    public void gradingGivesStudentDetailsTheirOwnSpaceAboveBalancedNavigation() {
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            Bundle args = new Bundle();
            args.putString("assignmentId", "test-assignment");
            args.putString("submissionsJson", "[" + FIRST_SUBMISSION
                    + ",{\"studentId\":\"student2\",\"studentName\":\"Nguyễn Văn An\"}]");
            host.onActivity(activity -> nav(activity).getNavController().navigate(R.id.nav_lecturer_grading, args));
            awaitText(R.id.tvStudentName, STUDENT);
            host.onActivity(activity -> {
                TextView name = activity.findViewById(R.id.tvStudentName);
                TextView code = activity.findViewById(R.id.tvStudentCode);
                View previous = activity.findViewById(R.id.btnPrevStudent);
                View next = activity.findViewById(R.id.btnNextStudent);
                assertTrue("Both controls should sit below the student details",
                        screenY(previous) >= screenY(code) + code.getHeight()
                                && screenY(next) >= screenY(code) + code.getHeight());
                assertTrue("Navigation controls should have equal width", Math.abs(previous.getWidth() - next.getWidth()) <= 1);
                assertTrue("Student name should fit", name.getLayout().getEllipsisCount(name.getLineCount() - 1) == 0);
                assertEquals(1, code.getLineCount());
            });
            onView(withId(R.id.tvSubmissionDate)).check(matches(withText("Nộp lúc: 14/12/2026 · 22:15")));
            onView(withId(R.id.btnNextStudent)).perform(click());
            awaitText(R.id.tvStudentName, "Nguyễn Văn An");
            onView(withId(R.id.btnPrevStudent)).perform(click());
            awaitText(R.id.tvStudentName, STUDENT);
        }
    }

    @Test
    public void gradingConflictPreservesEnteredValuesAndRetriesWithFreshVersions() throws Exception {
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            Bundle args = new Bundle();
            args.putString("assignmentId", "test-assignment");
            args.putString("submissionsJson", "[" + FIRST_SUBMISSION + "," + SECOND_SUBMISSION + "]");
            host.onActivity(activity -> nav(activity).getNavController().navigate(R.id.nav_lecturer_grading, args));
            long deadline = SystemClock.uptimeMillis() + 5000;
            boolean[] sent = {false};
            while (!sent[0]) {
                assertTrue("Expected the form to load fresh versions", SystemClock.uptimeMillis() < deadline);
                host.onActivity(activity -> {
                    View save = activity.findViewById(R.id.btnSaveDraft);
                    if (save == null || !save.isEnabled()) return;
                    ((EditText) activity.findViewById(R.id.etScore)).setText("8,5");
                    ((EditText) activity.findViewById(R.id.etFeedback)).setText("Nhận xét giữ lại");
                    sent[0] = save.performClick();
                });
                if (!sent[0]) SystemClock.sleep(50);
            }
            String first = draftRequests.poll(5, TimeUnit.SECONDS);
            assertNotNull(first);
            assertEquals("submission-1", new JSONObject(first).getString("submissionVersion"));
            awaitText(R.id.tvGradeReviewStatus, context.getString(R.string.grading_review_updated));
            onView(withId(R.id.etScore)).check(matches(withText("8,5")));
            onView(withId(R.id.etFeedback)).check(matches(withText("Nhận xét giữ lại")));
            host.onActivity(activity -> assertTrue(activity.findViewById(R.id.btnSaveDraft).performClick()));
            String retried = draftRequests.poll(5, TimeUnit.SECONDS);
            assertNotNull(retried);
            JSONObject payload = new JSONObject(retried);
            assertEquals("submission-2", payload.getString("submissionVersion"));
            assertEquals("draft-2", payload.getString("draftVersion"));
            assertEquals(8.5, payload.getDouble("score"), 0.0);
            assertEquals("Nhận xét giữ lại", payload.getString("feedback"));
        }
    }

    @Test
    public void uploadedAttachmentDisplaysItsNameAndSendsTheSelectedDeadline() throws Exception {
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            Bundle args = new Bundle();
            args.putString("classId", "test-class");
            host.onActivity(activity -> nav(activity).getNavController()
                    .navigate(R.id.nav_lecturer_create_assignment, args));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            host.onActivity(activity -> {
                Fragment fragment = nav(activity).getChildFragmentManager().getPrimaryNavigationFragment();
                MultipartBody.Part file = MultipartBody.Part.createFormData("file", "de-bai.pdf",
                        RequestBody.create(MediaType.get("application/pdf"), "file"));
                new ViewModelProvider(fragment).get(GradingViewModel.class)
                        .uploadFile(file, RequestBody.create(MediaType.get("text/plain"), "assignments"));
            });
            awaitText(R.id.btnPickAssignmentFile, "Đã đính kèm: de-bai.pdf");
            onView(withText(containsString(FILE_PATH))).check(doesNotExist());
            host.onActivity(activity -> {
                assertDateTimeFieldFits(activity.findViewById(R.id.etDueDate));
                assertDateTimeFieldFits(activity.findViewById(R.id.etDueTime));
            });
            host.recreate();
            awaitText(R.id.btnPickAssignmentFile, "Đã đính kèm: de-bai.pdf");
            onView(withText(containsString(FILE_PATH))).check(doesNotExist());
            host.onActivity(activity -> {
                ((EditText) activity.findViewById(R.id.etAssignmentTitle)).setText("Bài thử");
                ((EditText) activity.findViewById(R.id.etDueDate)).setText("2030-12-14");
                ((EditText) activity.findViewById(R.id.etDueTime)).setText("23:59");
            });
            onView(withId(R.id.btnSubmitCreateAssignment)).perform(scrollTo(), click());
            JSONObject request = createdAssignment();
            assertEquals(FILE_PATH, request.getString("attachmentUrl"));
            assertEquals("2030-12-14T23:59:00", request.getString("deadline"));
        }
    }

    @Test
    public void lecturerCanStillAddAnExternalLinkExplicitly() throws Exception {
        String url = "https://example.com/de-bai.pdf";
        try (ActivityScenario<LecturerMainActivity> host = ActivityScenario.launch(LecturerMainActivity.class)) {
            Bundle args = new Bundle();
            args.putString("classId", "test-class");
            host.onActivity(activity -> nav(activity).getNavController()
                    .navigate(R.id.nav_lecturer_create_assignment, args));
            onView(withId(R.id.etAttachmentUrl)).check(matches(not(isDisplayed())));
            onView(withId(R.id.btnAddAttachmentLink)).perform(scrollTo(), click());
            onView(withId(R.id.etAttachmentUrl)).check(matches(isDisplayed()));
            host.onActivity(activity -> {
                ((EditText) activity.findViewById(R.id.etAssignmentTitle)).setText("Bài thử");
                ((EditText) activity.findViewById(R.id.etAttachmentUrl)).setText(url);
            });
            onView(withId(R.id.btnSubmitCreateAssignment)).perform(scrollTo(), click());
            assertEquals(url, createdAssignment().getString("attachmentUrl"));
        }
    }

    private JSONObject createdAssignment() throws Exception {
        String request = creationRequests.poll(5, TimeUnit.SECONDS);
        assertNotNull("Create assignment request was not sent", request);
        return new JSONObject(request);
    }

    private static NavHostFragment nav(LecturerMainActivity activity) {
        return (NavHostFragment) activity.getSupportFragmentManager().findFragmentById(R.id.nav_host_lecturer);
    }

    private static void assertDateTimeFieldFits(TextView field) {
        assertEquals(field.getText() + " should fit on one line", 1, field.getLineCount());
        assertTrue(field.getLayout().getLineWidth(0) <= field.getWidth()
                - field.getCompoundPaddingLeft() - field.getCompoundPaddingRight());
    }

    private static int screenY(View view) {
        int[] position = new int[2];
        view.getLocationOnScreen(position);
        return position[1];
    }

    private static void awaitText(int id, String text) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (true) {
            try {
                onView(allOf(withId(id), withText(text))).check(matches(isDisplayed()));
                return;
            } catch (NoMatchingViewException | AssertionError mismatch) {
                if (SystemClock.uptimeMillis() >= deadline) throw mismatch;
                SystemClock.sleep(50);
            }
        }
    }
}
