package com.ppquang06.uniclassapp.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import androidx.annotation.Nullable;
import androidx.core.location.LocationCompat;
import androidx.core.location.LocationManagerCompat;

import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.ppquang06.uniclassapp.data.model.request.AttendanceLocationRequest;

import java.util.concurrent.TimeUnit;

public final class HardwareSensorAttendanceHelper {
    private static final long TIMEOUT_MS = 18_000;
    private static final long MAX_AGE_NS = TimeUnit.SECONDS.toNanos(30);
    private static final double MAX_ACCURACY_METERS = 50;

    public enum SampleProblem { UNAVAILABLE, INACCURATE, MOCK }

    public interface Listener {
        void onResult(@Nullable AttendanceLocationRequest sample, @Nullable SampleProblem problem);
    }

    private HardwareSensorAttendanceHelper() {}

    @Nullable
    public static String getDeviceId(@Nullable Context context) {
        if (context == null) return null;
        try {
            String id = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
            return id == null || id.trim().isEmpty() || "9774d56d682e549c".equalsIgnoreCase(id.trim())
                    ? null : id.trim();
        } catch (SecurityException e) {
            return null;
        }
    }

    public static boolean isLocationEnabled(Context context) {
        LocationManager manager = context.getSystemService(LocationManager.class);
        return manager != null && LocationManagerCompat.isLocationEnabled(manager);
    }

    @SuppressLint("MissingPermission")
    public static Runnable getCurrentLocation(Context context, Listener listener) {
        long requestedAt = SystemClock.elapsedRealtimeNanos();
        Handler main = new Handler(Looper.getMainLooper());
        CancellationTokenSource cancellation = new CancellationTokenSource();
        SampleDelivery delivery = new SampleDelivery(listener);
        Runnable timeout = () -> {
            cancellation.cancel();
            delivery.finish(null, SampleProblem.UNAVAILABLE);
        };
        main.postDelayed(timeout, TIMEOUT_MS);
        try {
            CurrentLocationRequest request = new CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setMaxUpdateAgeMillis(0)
                    .setDurationMillis(TIMEOUT_MS)
                    .build();
            LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(request, cancellation.getToken())
                    .addOnCompleteListener(task -> {
                        main.removeCallbacks(timeout);
                        if (task.isSuccessful()) deliverLocation(task.getResult(), requestedAt, delivery);
                        else delivery.finish(null, SampleProblem.UNAVAILABLE);
                    });
        } catch (RuntimeException e) {
            main.post(timeout);
        }
        return () -> {
            delivery.cancel();
            main.removeCallbacks(timeout);
            cancellation.cancel();
        };
    }

    private static void deliverLocation(@Nullable Location location, long requestedAt, SampleDelivery delivery) {
        if (location == null) {
            delivery.finish(null, SampleProblem.UNAVAILABLE);
            return;
        }
        long now = SystemClock.elapsedRealtimeNanos();
        long sampledAt = location.getElapsedRealtimeNanos();
        double latitude = location.getLatitude();
        double longitude = location.getLongitude();
        double accuracy = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
        boolean mock = LocationCompat.isMock(location);
        SampleProblem problem = validateSample(requestedAt, now, sampledAt, accuracy, mock, latitude, longitude);
        AttendanceLocationRequest sample = problem == null
                ? new AttendanceLocationRequest(latitude, longitude, accuracy, mock, TimeUnit.NANOSECONDS.toMillis(now - sampledAt))
                : null;
        delivery.finish(sample, problem);
    }

    @Nullable
    static SampleProblem validateSample(long requestedAt, long now, long sampledAt, double accuracy,
                                        boolean mock, double latitude, double longitude) {
        if (mock) return SampleProblem.MOCK;
        if (sampledAt < requestedAt || sampledAt > now || now - sampledAt > MAX_AGE_NS
                || !Double.isFinite(latitude) || Math.abs(latitude) > 90
                || !Double.isFinite(longitude) || Math.abs(longitude) > 180) return SampleProblem.UNAVAILABLE;
        if (!Double.isFinite(accuracy) || accuracy <= 0 || accuracy > MAX_ACCURACY_METERS) return SampleProblem.INACCURATE;
        return null;
    }

    static final class SampleDelivery {
        @Nullable private Listener listener;

        SampleDelivery(Listener listener) {
            this.listener = listener;
        }

        void finish(@Nullable AttendanceLocationRequest sample, @Nullable SampleProblem problem) {
            Listener pending = listener;
            cancel();
            if (pending != null) pending.onResult(sample, problem);
        }

        void cancel() {
            listener = null;
        }
    }
}
