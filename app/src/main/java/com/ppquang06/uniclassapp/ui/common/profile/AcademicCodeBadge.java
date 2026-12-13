package com.ppquang06.uniclassapp.ui.common.profile;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.StringRes;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.utils.AcademicProfileHelper;

public final class AcademicCodeBadge {
    private AcademicCodeBadge() {}

    public static void bind(TextView badge, @StringRes int labelResource, String code) {
        Context context = badge.getContext();
        String label = context.getString(labelResource);
        String display = context.getString(R.string.profile_code_value, label, code);
        badge.setText(display);
        boolean issued = !AcademicProfileHelper.NOT_SET_LABEL.equals(code);
        badge.setEnabled(issued);
        badge.setContentDescription(issued
                ? context.getString(R.string.profile_copy_code_description, display) : display);
        badge.setOnClickListener(issued ? view -> {
            ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(label, code));
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, context.getString(R.string.profile_code_copied, label),
                            Toast.LENGTH_SHORT).show();
                }
            }
        } : null);
    }
}
