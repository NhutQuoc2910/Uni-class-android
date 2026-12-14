package com.ppquang06.uniclassapp.ui.common.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.request.ChangePasswordRequest;
import com.ppquang06.uniclassapp.data.model.request.RequestChangePasswordOtpRequest;
import com.ppquang06.uniclassapp.data.model.response.ChangePasswordOtpResponse;
import com.ppquang06.uniclassapp.data.repository.UserRepository;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ChangePasswordOtpFlowTest {
    private static final Gson GSON = new Gson();
    private static final String OTP_RESPONSE = "{\"success\":true,\"data\":{\"maskedEmail\":\"s***@example.test\","
            + "\"expiresInSeconds\":300,\"resendAfterSeconds\":60}}";
    private final UserClassApiService api = new Retrofit.Builder()
            .baseUrl("https://profile.test/api/v1/")
            .addConverterFactory(GsonConverterFactory.create())
            .build().create(UserClassApiService.class);

    @Before
    public void useSynchronousViewModelExecutor() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable task) { task.run(); }
            @Override public void postToMainThread(Runnable task) { task.run(); }
            @Override public boolean isMainThread() { return true; }
        });
    }

    @After
    public void restoreViewModelExecutor() {
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test
    public void sendOtpPostsOnlyTheCurrentPassword() throws Exception {
        Request request = api.requestPasswordOtp(new RequestChangePasswordOtpRequest("OldPass123!")).request();
        assertEquals("POST", request.method());
        assertEquals("/api/v1/users/me/password/otp", request.url().encodedPath());
        assertJsonBody("{\"currentPassword\":\"OldPass123!\"}", request);
    }

    @Test
    public void confirmationPutsTheSixDigitStringWithBothPasswords() throws Exception {
        String json = "{\"currentPassword\":\"OldPass123!\",\"newPassword\":\"NewPass123!\",\"otpCode\":\"012345\"}";
        Request request = api.changePassword(new ChangePasswordRequest("OldPass123!", "NewPass123!", "012345")).request();
        assertEquals("PUT", request.method());
        assertEquals("/api/v1/users/me/password", request.url().encodedPath());
        assertJsonBody(json, request);
    }

    @Test
    public void serverCooldownAndExpiryUseSeparateMonotonicDeadlines() {
        ChangePasswordOtpResponse response = GSON.fromJson("{\"maskedEmail\":\"s***@example.test\","
                + "\"expiresInSeconds\":300,\"resendAfterSeconds\":60}", ChangePasswordOtpResponse.class);
        PasswordOtpChallenge challenge = new PasswordOtpChallenge(response, 5000);

        assertEquals("s***@example.test", challenge.getMaskedEmail());
        assertEquals(60, challenge.resendSecondsLeft(5000));
        assertEquals(1, challenge.resendSecondsLeft(64999));
        assertEquals(0, challenge.resendSecondsLeft(65000));
        assertFalse(challenge.isExpired(304999));
        assertTrue(challenge.isExpired(305000));
    }

    @Test
    public void otpTimeElapsesEvenWhenTheViewStartsObservingAfterTheResponse() throws Exception {
        AtomicLong clock = new AtomicLong(5000);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> new Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("Fixture")
                .body(ResponseBody.create(OTP_RESPONSE, null)).build()).build();
        ProfileViewModel viewModel = new ProfileViewModel(new Application(),
                new UserRepository(createOtpFixture(client)), clock::get);
        try {
            viewModel.requestPasswordOtp("OldPass123!");
            client.dispatcher().executorService().shutdown();
            assertTrue(client.dispatcher().executorService().awaitTermination(5, TimeUnit.SECONDS));

            clock.set(70000);
            var response = viewModel.getPasswordOtpState().getValue();
            assertTrue(response.isSuccess());
            PasswordOtpChallenge challenge = new PasswordOtpChallenge(response.getData(),
                    viewModel.getPasswordOtpReceivedAt());
            assertEquals(0, challenge.resendSecondsLeft(clock.get()));
            assertEquals(235000, challenge.expiryMillisLeft(clock.get()));
            assertTrue(challenge.isExpired(305000));
        } finally {
            client.dispatcher().executorService().shutdownNow();
        }
    }

    @Test
    public void viewModelNeverSendsOtpOtherThanSixAsciiDigits() {
        ProfileViewModel viewModel = new ProfileViewModel(new UserRepository(api));
        for (String malformed : new String[]{null, "12345", "1234567", " 012345", "١٢٣٤٥٦", "０１２３４５"}) {
            viewModel.changePassword("OldPass123!", "NewPass123!", malformed);
            assertTrue(viewModel.getChangePasswordState().getValue().isIdle());
        }
        assertTrue(viewModel.getActiveCalls().isEmpty());
    }

    @Test
    public void closingWhileSendingCancelsTheCallAndClearsRequestState() throws Exception {
        CountDownLatch requestStarted = new CountDownLatch(1);
        CountDownLatch allowResponse = new CountDownLatch(1);
        AtomicInteger requests = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.incrementAndGet();
            requestStarted.countDown();
            try {
                if (!allowResponse.await(5, TimeUnit.SECONDS)) throw new IOException("fixture timeout");
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new IOException(error);
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("Fixture").body(ResponseBody.create(OTP_RESPONSE, null)).build();
        }).build();
        ProfileViewModel viewModel = new ProfileViewModel(new UserRepository(createOtpFixture(client)));
        try {
            viewModel.requestPasswordOtp("OldPass123!");
            assertTrue(requestStarted.await(5, TimeUnit.SECONDS));
            Call<?> original = viewModel.getActiveCalls().iterator().next();
            assertTrue(viewModel.getPasswordOtpState().getValue().isLoading());
            viewModel.requestPasswordOtp("OldPass123!");
            assertEquals(1, viewModel.getActiveCalls().size());
            viewModel.changePassword("OldPass123!", "NewPass123!", "012345");
            assertTrue(viewModel.getChangePasswordState().getValue().isIdle());

            viewModel.closePasswordForm();
            assertTrue(original.isCanceled());
            assertTrue(viewModel.getActiveCalls().isEmpty());
            allowResponse.countDown();
            client.dispatcher().executorService().shutdown();
            assertTrue(client.dispatcher().executorService().awaitTermination(5, TimeUnit.SECONDS));
            assertTrue(viewModel.getPasswordOtpState().getValue().isIdle());
            assertEquals(1, requests.get());
        } finally {
            allowResponse.countDown();
            client.dispatcher().executorService().shutdownNow();
        }
    }

    private UserClassApiService createOtpFixture(OkHttpClient client) {
        return new Retrofit.Builder().baseUrl("https://profile.test/api/v1/")
                .client(client).callbackExecutor(Runnable::run)
                .addConverterFactory(GsonConverterFactory.create()).build().create(UserClassApiService.class);
    }

    private void assertJsonBody(String expectedJson, Request request) throws Exception {
        Buffer body = new Buffer();
        request.body().writeTo(body);
        assertEquals(JsonParser.parseString(expectedJson), JsonParser.parseString(body.readUtf8()));
    }
}
