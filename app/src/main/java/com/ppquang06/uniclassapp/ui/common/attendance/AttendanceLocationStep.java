package com.ppquang06.uniclassapp.ui.common.attendance;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.utils.HardwareSensorAttendanceHelper;

final class AttendanceLocationStep {
    private static final String FINE = Manifest.permission.ACCESS_FINE_LOCATION;
    private static final String COARSE = Manifest.permission.ACCESS_COARSE_LOCATION;
    private static final String ASKED = "asked";
    private static final String ASKED_PRECISE = "askedPrecise";

    interface Screen {
        boolean canResumeLocation();
        void showLocationState(int text, int action, Runnable onClick);
        void measureLocation();
    }

    private final Fragment fragment;
    private final Screen screen;
    private final ActivityResultLauncher<String[]> permissions;
    private final ActivityResultLauncher<Intent> settings;

    AttendanceLocationStep(Fragment fragment, Screen screen) {
        this.fragment = fragment;
        this.screen = screen;
        permissions = fragment.registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                ignored -> resume());
        settings = fragment.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                ignored -> resume());
    }

    void start(boolean lecturer) {
        Context context = fragment.requireContext();
        if (!hasPermission(FINE)) {
            boolean approximate = hasPermission(COARSE);
            String key = approximate ? ASKED_PRECISE : ASKED;
            if (preferences().getBoolean(key, false) && !fragment.shouldShowRequestPermissionRationale(FINE)) {
                screen.showLocationState(R.string.attendance_app_settings_help, R.string.attendance_app_settings,
                        () -> settings.launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.getPackageName(), null))));
            } else {
                int text = approximate ? R.string.attendance_precise_help
                        : lecturer ? R.string.attendance_permission_lecturer : R.string.attendance_permission_student;
                screen.showLocationState(text, approximate ? R.string.attendance_precise : R.string.attendance_grant, () -> {
                    preferences().edit().putBoolean(key, true).apply();
                    permissions.launch(new String[]{FINE, COARSE});
                });
            }
        } else if (!HardwareSensorAttendanceHelper.isLocationEnabled(context)) {
            screen.showLocationState(R.string.attendance_enable_location_help, R.string.attendance_enable_location,
                    () -> settings.launch(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        } else {
            screen.measureLocation();
        }
    }

    private void resume() {
        if (screen.canResumeLocation()) start(fragment.getArguments() != null && fragment.getArguments().getBoolean("lecturer"));
    }

    private boolean hasPermission(String permission) {
        return ContextCompat.checkSelfPermission(fragment.requireContext(), permission) == PackageManager.PERMISSION_GRANTED;
    }

    private SharedPreferences preferences() {
        return fragment.requireContext().getSharedPreferences("attendanceLocation", Context.MODE_PRIVATE);
    }
}
