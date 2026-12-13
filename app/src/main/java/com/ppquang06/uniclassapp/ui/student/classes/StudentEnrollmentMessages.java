package com.ppquang06.uniclassapp.ui.student.classes;

import android.content.Context;

import androidx.annotation.StringRes;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.UiState;

final class StudentEnrollmentMessages {

    private StudentEnrollmentMessages() {}

    static String errorMessage(Context context, UiState<?> state, @StringRes int fallback) {
        switch (state.getErrorCode()) {
            case 40904:
                return context.getString(R.string.student_enrollment_error_full);
            case 40034:
                return context.getString(R.string.student_enrollment_error_closed);
            case 40015:
                return context.getString(R.string.student_enrollment_error_archived);
            case 40008:
                return context.getString(R.string.student_enrollment_error_already_registered);
            default:
                return state.getMessage() != null ? state.getMessage() : context.getString(fallback);
        }
    }
}
