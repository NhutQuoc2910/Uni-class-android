package com.ppquang06.uniclassapp.utils;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.CountDownTimer;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.ppquang06.uniclassapp.R;

public class OtpInputController {

    public interface OnOtpCompleteListener {
        void onOtpComplete(String otpCode);
    }

    private final Activity activity;
    private final EditText[] otpBoxes;
    private final TextView tvResendTimer;
    private final OnOtpCompleteListener onOtpCompleteListener;

    private CountDownTimer countDownTimer;
    private boolean isAutoFilling = false;
    private boolean isVerifying = false;

    public OtpInputController(Activity activity,
                              EditText[] otpBoxes,
                              TextView tvResendTimer,
                              OnOtpCompleteListener onOtpCompleteListener) {
        this.activity = activity;
        this.otpBoxes = otpBoxes;
        this.tvResendTimer = tvResendTimer;
        this.onOtpCompleteListener = onOtpCompleteListener;
        setupOtpInputs();
    }

    private void setupOtpInputs() {
        for (int i = 0; i < otpBoxes.length; i++) {
            final int index = i;
            otpBoxes[index].setOnFocusChangeListener((v, hasFocus) -> updateBoxBackground(index, hasFocus));
            otpBoxes[index].addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (isAutoFilling) return;
                    if (s != null && s.length() > 1) {
                        String sixDigits = AuthUiHelper.extractSixDigits(s);
                        if (sixDigits != null) {
                            fillOtpCode(sixDigits);
                            return;
                        }
                    }
                    updateBoxBackground(index, otpBoxes[index].hasFocus());
                    if (s != null && s.length() == 1 && index < otpBoxes.length - 1) {
                        otpBoxes[index + 1].requestFocus();
                    }
                    checkAndTriggerAutoVerify();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });

            otpBoxes[index].setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DEL) {
                    if (otpBoxes[index].getText().length() == 0 && index > 0) {
                        otpBoxes[index - 1].requestFocus();
                        otpBoxes[index - 1].setText("");
                        return true;
                    }
                }
                return false;
            });
        }
        if (otpBoxes.length > 0) {
            otpBoxes[0].requestFocus();
        }
    }

    private void updateBoxBackground(int index, boolean hasFocus) {
        EditText box = otpBoxes[index];
        boolean hasText = box.getText() != null && box.getText().length() > 0;
        if (hasText) {
            box.setBackgroundResource(R.drawable.bg_nordic_otp_filled);
        } else if (hasFocus) {
            box.setBackgroundResource(R.drawable.bg_nordic_otp_active);
        } else {
            box.setBackgroundResource(R.drawable.bg_nordic_otp_idle);
        }
    }

    public void fillOtpCode(String code) {
        if (code == null || code.length() < 6 || otpBoxes.length < 6) return;
        isAutoFilling = true;
        for (int i = 0; i < 6; i++) {
            otpBoxes[i].setText(String.valueOf(code.charAt(i)));
            otpBoxes[i].setBackgroundResource(R.drawable.bg_nordic_otp_filled);
        }
        isAutoFilling = false;
        otpBoxes[5].requestFocus();
        otpBoxes[5].setSelection(1);
        checkAndTriggerAutoVerify();
    }

    public void pasteFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null && clipboard.hasPrimaryClip() && clipboard.getPrimaryClip() != null) {
            ClipData.Item item = clipboard.getPrimaryClip().getItemAt(0);
            if (item != null && item.getText() != null) {
                String sixDigits = AuthUiHelper.extractSixDigits(item.getText());
                if (sixDigits != null) {
                    fillOtpCode(sixDigits);
                    return;
                }
            }
        }
        Toast.makeText(activity, "Không tìm thấy mã OTP 6 chữ số trong bộ nhớ tạm", Toast.LENGTH_SHORT).show();
    }

    private void checkAndTriggerAutoVerify() {
        if (isVerifying) return;
        String fullCode = getOtpCode();
        if (fullCode.length() == 6) {
            hideKeyboard();
            if (onOtpCompleteListener != null) {
                onOtpCompleteListener.onOtpComplete(fullCode);
            }
        }
    }

    private void hideKeyboard() {
        View view = activity.getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }

    public String getOtpCode() {
        StringBuilder sb = new StringBuilder();
        for (EditText box : otpBoxes) {
            sb.append(box.getText() != null ? box.getText().toString().trim() : "");
        }
        return sb.toString();
    }

    public void clearOtpInputs() {
        isAutoFilling = true;
        for (EditText box : otpBoxes) {
            box.setText("");
            box.setBackgroundResource(R.drawable.bg_nordic_otp_idle);
        }
        isAutoFilling = false;
        if (otpBoxes.length > 0) {
            otpBoxes[0].requestFocus();
        }
    }

    public void setVerifying(boolean verifying) {
        this.isVerifying = verifying;
        for (EditText box : otpBoxes) {
            box.setEnabled(!verifying);
        }
    }

    public boolean isVerifying() {
        return isVerifying;
    }

    public void markVerified() {
        for (EditText box : otpBoxes) {
            box.setBackgroundResource(R.drawable.bg_nordic_otp_verified);
        }
    }

    public void startResendCountdown(long durationMs) {
        if (tvResendTimer == null) return;
        tvResendTimer.setEnabled(false);
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }
        countDownTimer = new CountDownTimer(durationMs, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                long seconds = (millisUntilFinished + 999) / 1000;
                tvResendTimer.setText(activity.getString(R.string.nordic_otp_resend_format, seconds));
            }

            @Override
            public void onFinish() {
                tvResendTimer.setEnabled(true);
                tvResendTimer.setText(R.string.nordic_otp_resend_now);
            }
        }.start();
    }

    public void release() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
    }
}
