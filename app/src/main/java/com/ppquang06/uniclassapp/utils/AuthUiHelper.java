package com.ppquang06.uniclassapp.utils;

import android.view.View;
import android.view.animation.CycleInterpolator;
import android.view.animation.TranslateAnimation;

import java.util.regex.Pattern;

public final class AuthUiHelper {

    private static final Pattern PATTERN_UPPER = Pattern.compile(".*[A-Z].*");
    private static final Pattern PATTERN_LOWER = Pattern.compile(".*[a-z].*");
    private static final Pattern PATTERN_DIGIT = Pattern.compile(".*[0-9].*");
    private static final Pattern PATTERN_SPECIAL = Pattern.compile(".*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?].*");

    public static final long OTP_COOLDOWN_MS = 60_000L;

    private AuthUiHelper() {}

    public static boolean hasMinLength(CharSequence s) {
        return s != null && s.length() >= 8;
    }

    public static boolean hasUppercase(CharSequence s) {
        return s != null && PATTERN_UPPER.matcher(s).matches();
    }

    public static boolean hasLowercase(CharSequence s) {
        return s != null && PATTERN_LOWER.matcher(s).matches();
    }

    public static boolean hasDigit(CharSequence s) {
        return s != null && PATTERN_DIGIT.matcher(s).matches();
    }

    public static boolean hasSpecialChar(CharSequence s) {
        return s != null && PATTERN_SPECIAL.matcher(s).matches();
    }

    public static boolean isPasswordValid(CharSequence s) {
        return hasMinLength(s)
                && hasUppercase(s)
                && hasLowercase(s)
                && hasDigit(s)
                && hasSpecialChar(s);
    }

    public static boolean doPasswordsMatch(CharSequence pass, CharSequence confirmPass) {
        if (pass == null || confirmPass == null) return false;
        return pass.toString().equals(confirmPass.toString());
    }

    public static String extractSixDigits(CharSequence input) {
        if (input == null) return null;
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isDigit(c)) {
                digits.append(c);
                if (digits.length() == 6) {
                    return digits.toString();
                }
            }
        }
        return digits.length() == 6 ? digits.toString() : null;
    }

    public static boolean shouldReuseActiveOtpCooldown(String currentEmail, String lastSentEmail, long nowMs, long lastSentAtMs, long cooldownDurationMs) {
        if (currentEmail == null || lastSentEmail == null) return false;
        String cleanCurrent = currentEmail.trim().toLowerCase();
        String cleanLast = lastSentEmail.trim().toLowerCase();
        if (!cleanCurrent.equals(cleanLast)) return false;

        long elapsed = nowMs - lastSentAtMs;
        return elapsed >= 0 && elapsed < cooldownDurationMs;
    }

    public static long getRemainingCooldownSeconds(long nowMs, long lastSentAtMs, long cooldownDurationMs) {
        long elapsed = nowMs - lastSentAtMs;
        if (elapsed < 0 || elapsed >= cooldownDurationMs) {
            return 0;
        }
        return (cooldownDurationMs - elapsed + 999) / 1000;
    }

    public static String buildRegistrationSignature(String email, String fullName, String phone, String password, String role, String academicUnitKey) {
        String e = email != null ? email.trim().toLowerCase() : "";
        String f = fullName != null ? fullName.trim() : "";
        String p = phone != null ? phone.trim() : "";
        String pw = password != null ? password : "";
        String r = role != null ? role.trim().toUpperCase() : "";
        return e + "|" + f + "|" + p + "|" + pw.hashCode() + "|" + r + "|" + academicUnitKey;
    }

    public static boolean shouldReuseActiveOtpCooldownForSignature(String currentSignature,
                                                                   String lastSignature,
                                                                   long nowMs,
                                                                   long lastSentAtMs,
                                                                   long cooldownDurationMs) {
        if (currentSignature == null || lastSignature == null || !currentSignature.equals(lastSignature)) {
            return false;
        }
        long elapsed = nowMs - lastSentAtMs;
        return elapsed >= 0 && elapsed < cooldownDurationMs;
    }

    public static void applySystemAndImeInsets(View root) {
        if (root == null) return;
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets systemBars =
                    insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            androidx.core.graphics.Insets ime =
                    insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
            int bottom = Math.max(systemBars.bottom, ime.bottom);
            view.setPadding(
                    initialLeft + systemBars.left,
                    initialTop + systemBars.top,
                    initialRight + systemBars.right,
                    initialBottom + bottom
            );
            return insets;
        });
    }

    public static void bindPasswordToggle(android.widget.EditText editText, android.widget.ImageView toggleIcon) {
        if (editText == null || toggleIcon == null) return;
        final boolean[] visible = {false};
        toggleIcon.setOnClickListener(v -> {
            visible[0] = !visible[0];
            if (visible[0]) {
                editText.setTransformationMethod(android.text.method.HideReturnsTransformationMethod.getInstance());
                toggleIcon.setImageResource(com.ppquang06.uniclassapp.R.drawable.ic_eye_off);
            } else {
                editText.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
                toggleIcon.setImageResource(com.ppquang06.uniclassapp.R.drawable.ic_eye);
            }
            if (editText.getText() != null) {
                editText.setSelection(editText.getText().length());
            }
        });
    }

    public static void bindClearErrorOnType(android.widget.EditText editText,
                                            View container,
                                            android.widget.TextView errorTv) {
        if (editText == null) return;
        editText.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                clearInlineError(container, errorTv);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });
    }

    public static void clearInlineError(View container, android.widget.TextView errorTv) {
        if (errorTv != null) {
            errorTv.setVisibility(View.GONE);
        }
        if (container != null) {
            container.setBackgroundResource(com.ppquang06.uniclassapp.R.drawable.bg_nordic_input_selector);
        }
    }

    public static void showInlineError(View container,
                                       android.widget.TextView errorTv,
                                       String message,
                                       android.widget.EditText editText) {
        if (errorTv != null) {
            errorTv.setText(message);
            errorTv.setVisibility(View.VISIBLE);
        }
        if (container != null) {
            container.setBackgroundResource(com.ppquang06.uniclassapp.R.drawable.bg_nordic_input_error);
            shakeView(container);
        }
        if (editText != null) {
            editText.requestFocus();
        }
    }

    public static void updatePasswordSecurityChips(android.content.Context context,
                                                   CharSequence password,
                                                   android.widget.TextView chipLen,
                                                   android.widget.TextView chipUpper,
                                                   android.widget.TextView chipLower,
                                                   android.widget.TextView chipDigit,
                                                   android.widget.TextView chipSpecial) {
        if (context == null) return;
        setSecurityChipState(context, chipLen, hasMinLength(password),
                context.getString(com.ppquang06.uniclassapp.R.string.nordic_sec_rule_len));
        setSecurityChipState(context, chipUpper, hasUppercase(password),
                context.getString(com.ppquang06.uniclassapp.R.string.nordic_sec_rule_upper));
        setSecurityChipState(context, chipLower, hasLowercase(password),
                context.getString(com.ppquang06.uniclassapp.R.string.nordic_sec_rule_lower));
        setSecurityChipState(context, chipDigit, hasDigit(password),
                context.getString(com.ppquang06.uniclassapp.R.string.nordic_sec_rule_num));
        setSecurityChipState(context, chipSpecial, hasSpecialChar(password),
                context.getString(com.ppquang06.uniclassapp.R.string.nordic_sec_rule_special));
    }

    private static void setSecurityChipState(android.content.Context context,
                                             android.widget.TextView chip,
                                             boolean isMet,
                                             String label) {
        if (chip == null) return;
        if (isMet) {
            chip.setText("✓ " + label);
            chip.setBackgroundResource(com.ppquang06.uniclassapp.R.drawable.bg_nordic_chip_security_active);
            chip.setTextColor(androidx.core.content.ContextCompat.getColor(
                    context, com.ppquang06.uniclassapp.R.color.nordic_frosted_silver));
        } else {
            chip.setText("○ " + label);
            chip.setBackgroundResource(com.ppquang06.uniclassapp.R.drawable.bg_nordic_chip_security_idle);
            chip.setTextColor(androidx.core.content.ContextCompat.getColor(
                    context, com.ppquang06.uniclassapp.R.color.nordic_muted_steel));
        }
    }

    public static void shakeView(View view) {
        if (view == null) return;
        TranslateAnimation shake = new TranslateAnimation(0, 10, 0, 0);
        shake.setDuration(300);
        shake.setInterpolator(new CycleInterpolator(4));
        view.startAnimation(shake);
    }
}
