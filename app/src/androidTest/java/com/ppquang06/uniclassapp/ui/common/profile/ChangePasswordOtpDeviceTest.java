package com.ppquang06.uniclassapp.ui.common.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.ui.student.StudentMainActivity;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

@RunWith(AndroidJUnit4.class)
public class ChangePasswordOtpDeviceTest {
    private static final String CURRENT = "OldPass123!";
    private static final String NEW_PASSWORD = "NewPass123!";
    private static final String PROFILE = "{\"id\":\"12345678-1234-1234-1234-123456789abc\","
            + "\"fullName\":\"Sinh viên thử\",\"role\":\"ROLE_STUDENT\"}";

    private final AtomicInteger sends = new AtomicInteger();
    private final AtomicInteger confirmations = new AtomicInteger();
    private final CountDownLatch allowFirstConfirmation = new CountDownLatch(1);
    private final AtomicReference<JsonObject> sentBody = new AtomicReference<>();
    private final AtomicReference<JsonObject> confirmedBody = new AtomicReference<>();
    private final Context context = ApplicationProvider.getApplicationContext();
    private Field retrofitField;
    private Retrofit previousRetrofit;

    @Before
    public void startFixture() throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .grantRuntimePermission(context.getPackageName(), Manifest.permission.POST_NOTIFICATIONS);
        }
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            switch (request.url().encodedPath()) {
                case "/users/me":
                    return reply(request, 200, "{\"success\":true,\"data\":" + PROFILE + "}");
                case "/users/me/password/otp":
                    sentBody.set(readJson(request));
                    if (sends.incrementAndGet() == 1) {
                        return reply(request, 503, "{\"success\":false,\"message\":\"Không gửi được mã thử\"}");
                    }
                    return reply(request, 200, "{\"success\":true,\"data\":{\"maskedEmail\":\"s***@example.test\","
                            + "\"expiresInSeconds\":300,\"resendAfterSeconds\":2}}");
                case "/users/me/password":
                    if (confirmations.incrementAndGet() == 1) {
                        try {
                            if (!allowFirstConfirmation.await(5, TimeUnit.SECONDS)) {
                                throw new IOException("Timed out waiting to release OTP confirmation");
                            }
                        } catch (InterruptedException error) {
                            Thread.currentThread().interrupt();
                            throw new IOException(error);
                        }
                    }
                    JsonObject input = readJson(request);
                    confirmedBody.set(input);
                    return "012345".equals(input.get("otpCode").getAsString())
                            ? reply(request, 200, "{\"success\":true}")
                            : reply(request, 400, "{\"success\":false,\"code\":40003,\"message\":\"Mã thử không đúng\"}");
                default:
                    return reply(request, 503, "{}");
            }
        }).build();
        Retrofit fixture = new Retrofit.Builder().baseUrl("https://password-test.invalid/")
                .client(client).addConverterFactory(GsonConverterFactory.create()).build();
        retrofitField = ApiClient.class.getDeclaredField("retrofit");
        retrofitField.setAccessible(true);
        previousRetrofit = (Retrofit) retrofitField.get(null);
        retrofitField.set(null, fixture);
        SessionManager.getInstance(context).saveAuth("password-test-student",
                new Gson().fromJson(PROFILE, UserResponse.class), false);
    }

    @After
    public void restoreFixture() throws Exception {
        SessionManager.getInstance(context).clearSession();
        if (retrofitField != null) retrofitField.set(null, previousRetrofit);
    }

    @Test
    public void passwordFormWaitsForOtpAndClearsSecretsOnSuccess() {
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            ChangePasswordBottomSheetDialogFragment sheet = openSheet(host);
            View form = sheet.requireView();
            runOnMain(() -> {
                fillPasswords(form);
                form.findViewById(R.id.btnSubmitChangePassword).performClick();
            });
            await("send failure appears", () -> containsText(form, R.id.tvPasswordError, "Không gửi được mã thử"));
            runOnMain(() -> {
                assertEquals(View.GONE, form.findViewById(R.id.tilPasswordOtp).getVisibility());
                assertEquals(CURRENT, input(form, R.id.etCurrentPassword).getText().toString());
                form.findViewById(R.id.btnSubmitChangePassword).performClick();
            });
            await("masked email appears", () -> containsText(form, R.id.tvPasswordOtpStatus, "s***@example.test"));
            assertEquals(JsonParser.parseString("{\"currentPassword\":\"OldPass123!\"}"), sentBody.get());
            runOnMain(() -> assertFalse(form.findViewById(R.id.btnResendPasswordOtp).isEnabled()));
            await("resend unlocks", () -> form.findViewById(R.id.btnResendPasswordOtp).isEnabled());
            runOnMain(() -> form.findViewById(R.id.btnResendPasswordOtp).performClick());
            await("resend sends a replacement", () -> sends.get() == 3 && form.findViewById(R.id.btnSubmitChangePassword).isEnabled());

            try {
                runOnMain(() -> {
                    input(form, R.id.etPasswordOtp).setText("12345");
                    form.findViewById(R.id.btnSubmitChangePassword).performClick();
                    assertEquals(context.getString(R.string.change_pass_otp_error_format), otpError(form));
                    assertEquals(0, confirmations.get());
                    input(form, R.id.etPasswordOtp).setText("012346");
                    form.findViewById(R.id.btnSubmitChangePassword).performClick();

                    assertFalse(sheet.isCancelable());
                    assertFalse(((BottomSheetDialog) sheet.requireDialog()).getBehavior().isHideable());
                    View cancel = form.findViewById(R.id.btnCancel);
                    assertFalse(cancel.isEnabled());
                    cancel.performClick();
                    assertTrue(sheet.requireDialog().isShowing());
                });
            } finally {
                allowFirstConfirmation.countDown();
            }
            await("invalid OTP appears", () -> "Mã thử không đúng".equals(otpError(form)));
            runOnMain(() -> {
                assertTrue(sheet.isCancelable());
                assertTrue(form.findViewById(R.id.btnCancel).isEnabled());
                assertEquals(CURRENT, input(form, R.id.etCurrentPassword).getText().toString());
                assertEquals(NEW_PASSWORD, input(form, R.id.etNewPassword).getText().toString());
                assertEquals(NEW_PASSWORD, input(form, R.id.etConfirmPassword).getText().toString());
                assertEquals("012346", input(form, R.id.etPasswordOtp).getText().toString());
                input(form, R.id.etPasswordOtp).setText("012345");
                form.findViewById(R.id.btnSubmitChangePassword).performClick();
            });
            await("successful form closes", () -> sheet.getView() == null);
            assertEquals("012345", confirmedBody.get().get("otpCode").getAsString());
            runOnMain(() -> assertInputCleared(form));
        }
    }

    @Test
    public void cancellingTheFormClearsSecretsEvenIfNothingWasSubmitted() {
        try (ActivityScenario<StudentMainActivity> host = ActivityScenario.launch(StudentMainActivity.class)) {
            ChangePasswordBottomSheetDialogFragment sheet = openSheet(host);
            View form = sheet.requireView();
            runOnMain(() -> {
                fillPasswords(form);
                form.findViewById(R.id.btnCancel).performClick();
            });
            await("cancelled form closes", () -> sheet.getView() == null);
            runOnMain(() -> assertInputCleared(form));
            assertEquals(0, sends.get());
            assertEquals(0, confirmations.get());
        }
    }

    private ChangePasswordBottomSheetDialogFragment openSheet(ActivityScenario<StudentMainActivity> host) {
        ChangePasswordBottomSheetDialogFragment sheet = ChangePasswordBottomSheetDialogFragment.newInstance();
        host.onActivity(activity -> sheet.showNow(activity.getSupportFragmentManager(), "password-otp-test"));
        return sheet;
    }

    private static void fillPasswords(View form) {
        input(form, R.id.etCurrentPassword).setText(CURRENT);
        input(form, R.id.etNewPassword).setText(NEW_PASSWORD);
        input(form, R.id.etConfirmPassword).setText(NEW_PASSWORD);
    }

    private static void assertInputCleared(View form) {
        assertEquals(0, input(form, R.id.etCurrentPassword).length());
        assertEquals(0, input(form, R.id.etNewPassword).length());
        assertEquals(0, input(form, R.id.etConfirmPassword).length());
        assertEquals(0, input(form, R.id.etPasswordOtp).length());
    }

    private static EditText input(View form, int id) {
        return form.findViewById(id);
    }

    private static String otpError(View form) {
        TextInputLayout otp = form.findViewById(R.id.tilPasswordOtp);
        return String.valueOf(otp.getError());
    }

    private static boolean containsText(View form, int id, String text) {
        TextView label = form.findViewById(id);
        return label.getVisibility() == View.VISIBLE && label.getText().toString().contains(text);
    }

    private static void await(String description, BooleanSupplier condition) {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        AtomicBoolean matched = new AtomicBoolean();
        do {
            runOnMain(() -> matched.set(condition.getAsBoolean()));
            if (matched.get()) return;
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue(description, matched.get());
    }

    private static void runOnMain(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }

    private static JsonObject readJson(Request request) throws IOException {
        Buffer body = new Buffer();
        request.body().writeTo(body);
        return JsonParser.parseString(body.readUtf8()).getAsJsonObject();
    }

    private static Response reply(Request request, int status, String json) {
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("Fixture")
                .body(ResponseBody.create(MediaType.get("application/json"), json)).build();
    }
}
