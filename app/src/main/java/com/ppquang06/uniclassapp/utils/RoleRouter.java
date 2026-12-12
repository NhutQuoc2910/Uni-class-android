package com.ppquang06.uniclassapp.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.ppquang06.uniclassapp.LoginActivity;
import com.ppquang06.uniclassapp.data.model.response.AuthResponse;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.ui.lecturer.LecturerMainActivity;
import com.ppquang06.uniclassapp.ui.student.StudentMainActivity;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceNavigation;

public final class RoleRouter {

    private RoleRouter() {
        // Utility class
    }

    public static boolean isLecturerRole(String role) {
        if (role == null) {
            return false;
        }
        String normalized = role.trim().toUpperCase();
        return "LECTURER".equals(normalized) || "ROLE_LECTURER".equals(normalized);
    }

    public static Class<? extends Activity> resolveTargetActivity(String role) {
        if (isLecturerRole(role)) {
            return LecturerMainActivity.class;
        }
        return StudentMainActivity.class;
    }

    public static boolean isValidAuthPayload(AuthResponse auth) {
        return auth != null
                && auth.getToken() != null
                && !auth.getToken().trim().isEmpty()
                && auth.getUser() != null;
    }

    public static void completeLoginAndNavigate(Activity activity,
                                                AuthResponse auth,
                                                boolean rememberMe,
                                                String welcomePrefix) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || !isValidAuthPayload(auth)) {
            return;
        }
        SessionManager.getInstance(activity).saveAuth(auth.getToken(), auth.getUser(), rememberMe);
        FcmTokenHelper.syncFcmToken(activity);

        String fullName = auth.getUser().getFullName() != null ? auth.getUser().getFullName() : "";
        String message = (welcomePrefix != null ? welcomePrefix : "") + (fullName.isEmpty() ? "" : " " + fullName);
        if (!message.trim().isEmpty()) {
            Toast.makeText(activity, message.trim(), Toast.LENGTH_SHORT).show();
        }
        navigateToHomeByRole(activity);
    }

    public static boolean ensureAuthenticatedAndRole(Activity activity, boolean expectLecturer) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return false;
        }
        SessionManager sessionManager = SessionManager.getInstance(activity);
        if (!sessionManager.isLoggedIn()) {
            logoutAndRedirectToLogin(activity, activity);
            return false;
        }
        UserResponse user = sessionManager.getUser();
        if (user != null && isLecturerRole(user.getRole()) != expectLecturer) {
            navigateToHomeByRole(activity);
            return false;
        }
        return true;
    }

    public static void logoutAndRedirectToLogin(Context context, Activity hostActivity) {
        if (context == null) {
            return;
        }
        SessionManager.getInstance(context).clearSession();
        Intent intent = new Intent(context, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
        if (hostActivity != null && !hostActivity.isFinishing()) {
            hostActivity.finish();
        }
    }

    public static void navigateToHomeByRole(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        UserResponse user = SessionManager.getInstance(activity).getUser();
        String role = user != null ? user.getRole() : null;
        Class<? extends Activity> target = resolveTargetActivity(role);

        Intent intent = new Intent(activity, target);
        if (!isLecturerRole(role)) AttendanceNavigation.copyNotificationTarget(activity.getIntent(), intent);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }
}
