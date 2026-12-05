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
    private final AtomicBoolean isHandlingUnauthorized = new AtomicBoolean(false);

    public AuthInterceptor(Context context) {
        this.context = context.getApplicationContext();
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request original = chain.request();
        String encodedPath = original.url().encodedPath();
        boolean isPublicAuthEndpoint = encodedPath.contains("/auth/");

        Request.Builder requestBuilder = original.newBuilder();
        if (!isPublicAuthEndpoint) {
            String token = SessionManager.getInstance(context).getToken();
            if (token != null && !token.trim().isEmpty()) {
                requestBuilder.header("Authorization", "Bearer " + token);
            }
        }
        if (original.header("Accept") == null) {
            requestBuilder.header("Accept", "application/json");
        }

        Response response = chain.proceed(requestBuilder.build());

        if (!isPublicAuthEndpoint && response.code() == 401) {
            SessionManager sessionManager = SessionManager.getInstance(context);
            if (sessionManager.isLoggedIn() && isHandlingUnauthorized.compareAndSet(false, true)) {
                sessionManager.clearSession();
                new Handler(Looper.getMainLooper()).post(() -> {
                    try {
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
