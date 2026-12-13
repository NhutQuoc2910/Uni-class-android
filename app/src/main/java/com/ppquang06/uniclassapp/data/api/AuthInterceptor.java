package com.ppquang06.uniclassapp.data.api;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.ppquang06.uniclassapp.LoginActivity;
import com.ppquang06.uniclassapp.utils.SessionManager;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

public class AuthInterceptor implements Interceptor {
    private final Context context;
    private final SessionManager.AuthSnapshot expected;
    private final AtomicBoolean isHandlingUnauthorized = new AtomicBoolean(false);

    public AuthInterceptor(Context context) {
        this(context, null);
    }

    AuthInterceptor(Context context, SessionManager.AuthSnapshot expected) {
        this.context = context.getApplicationContext();
        this.expected = expected;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request original = chain.request();
        String encodedPath = original.url().encodedPath();
        boolean isPublicAuthEndpoint = encodedPath.contains("/auth/");

        SessionManager session = SessionManager.getInstance(context);
        SessionManager.AuthSnapshot auth = session.captureAuth();
        if (expected != null && auth != expected) throw new IOException("Phiên đăng nhập đã thay đổi");

        Request.Builder requestBuilder = original.newBuilder();
        if (!isPublicAuthEndpoint) {
            String token = auth.token;
            if (token != null && !token.trim().isEmpty()) {
                requestBuilder.header("Authorization", "Bearer " + token);
            }
        }
        if (original.header("Accept") == null) {
            requestBuilder.header("Accept", "application/json");
        }

        Response response = chain.proceed(requestBuilder.build());

        if (!isPublicAuthEndpoint && response.code() == 401) {
            if (isHandlingUnauthorized.compareAndSet(false, true)) {
                if (!session.clearSessionIfCurrent(auth)) {
                    isHandlingUnauthorized.set(false);
                    return response;
                }
                new Handler(Looper.getMainLooper()).post(() -> {
                    try {
                        if (session.isLoggedIn()) return;
                        Intent intent = new Intent(context, LoginActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        context.startActivity(intent);
                    } finally {
                        isHandlingUnauthorized.set(false);
                    }
                });
            }
        }

        return response;
    }
}
