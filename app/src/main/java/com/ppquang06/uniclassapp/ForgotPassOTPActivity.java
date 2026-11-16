package com.ppquang06.uniclassapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.databinding.ActivityForgotPassOtpBinding;
import com.ppquang06.uniclassapp.ui.auth.AuthViewModel;
import com.ppquang06.uniclassapp.utils.AuthUiHelper;
import com.ppquang06.uniclassapp.utils.Constants;
import com.ppquang06.uniclassapp.utils.OtpInputController;
import com.ppquang06.uniclassapp.utils.RoleRouter;
import com.ppquang06.uniclassapp.utils.ThemeHelper;

public class ForgotPassOTPActivity extends AppCompatActivity {
    private static final long RESEND_INTERVAL = 60_000L;

    private ActivityForgotPassOtpBinding binding;
    private AuthViewModel authViewModel;
    private OtpInputController otpInputController;
    private String email = "";
    private String pendingOtp = "";
    private Runnable navigateResetRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPassOtpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AuthUiHelper.applySystemAndImeInsets(binding.getRoot());
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        email = getIntent().getStringExtra(Constants.EXTRA_EMAIL);
        if (email == null) email = "";

        binding.tvRecipientEmail.setText(email);

        setupOtpController();
        otpInputController.startResendCountdown(RESEND_INTERVAL);
        setupListeners();
        observeViewModel();
    }

    private void setupOtpController() {
        EditText[] otpBoxes = new EditText[]{
                binding.etOtp1, binding.etOtp2, binding.etOtp3,
                binding.etOtp4, binding.etOtp5, binding.etOtp6
        };
        otpInputController = new OtpInputController(
                this,
                otpBoxes,
                binding.tvResendTimer,
                this::verifyOtp
        );
    }

    private void observeViewModel() {
        authViewModel.getForgotPasswordState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }
            if (state.isLoading()) {
                binding.tvResendTimer.setText("Đang gửi...");
                binding.tvResendTimer.setEnabled(false);
            } else if (state.isSuccess()) {
                authViewModel.resetForgotPasswordState();
                Toast.makeText(ForgotPassOTPActivity.this, "Đã gửi lại mã OTP!", Toast.LENGTH_SHORT).show();
                otpInputController.clearOtpInputs();
                otpInputController.startResendCountdown(RESEND_INTERVAL);
            } else if (state.isError()) {
                String errorMsg = state.getMessage() != null ? state.getMessage() : "Gửi lại OTP thất bại";
                authViewModel.resetForgotPasswordState();
                Toast.makeText(ForgotPassOTPActivity.this, errorMsg, Toast.LENGTH_LONG).show();
                binding.tvResendTimer.setText(R.string.nordic_otp_resend_now);
                binding.tvResendTimer.setEnabled(true);
            }
        });

        authViewModel.getVerifyOtpState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }
            if (state.isLoading()) {
                setLoading(true);
            } else if (state.isSuccess()) {
                otpInputController.setVerifying(false);
                authViewModel.resetVerifyOtpState();
                showVerifiedSuccessUI();
                Toast.makeText(ForgotPassOTPActivity.this, "Xác thực OTP thành công!", Toast.LENGTH_SHORT).show();

                navigateResetRunnable = () -> {
                    if (isFinishing() || isDestroyed()) return;
                    Intent intent = new Intent(ForgotPassOTPActivity.this, ForgotPassNewActivity.class);
                    intent.putExtra(Constants.EXTRA_EMAIL, email);
                    intent.putExtra(Constants.EXTRA_OTP, pendingOtp);
                    startActivity(intent);
                    finish();
                };
                binding.layoutOtpBoxes.postDelayed(navigateResetRunnable, 800);
            } else if (state.isError()) {
                setLoading(false);
                String errorMsg = state.getMessage() != null
                        ? state.getMessage()
                        : "Mã OTP không chính xác hoặc đã hết hạn";
                authViewModel.resetVerifyOtpState();
                Toast.makeText(ForgotPassOTPActivity.this, errorMsg, Toast.LENGTH_LONG).show();
                AuthUiHelper.shakeView(binding.layoutOtpBoxes);
                otpInputController.clearOtpInputs();
            }
        });
    }

    private void resendOtp() {
        if (TextUtils.isEmpty(email)) {
            Toast.makeText(this, "Không có thông tin email", Toast.LENGTH_SHORT).show();
            return;
        }
        authViewModel.forgotPassword(email);
    }

    private void setupListeners() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnEditEmail.setOnClickListener(v -> finish());
        binding.tvBackToLogin.setOnClickListener(v -> RoleRouter.logoutAndRedirectToLogin(this, this));
        binding.tvResendTimer.setOnClickListener(v -> {
            if (v.isEnabled() && !otpInputController.isVerifying()) {
                resendOtp();
            }
        });
        binding.btnPasteOtp.setOnClickListener(v -> otpInputController.pasteFromClipboard());
    }

    private void verifyOtp(String otp) {
        if (otpInputController.isVerifying()) return;

        if (otp == null || otp.length() < 6) {
            Toast.makeText(this, "Vui lòng nhập đầy đủ 6 chữ số mã OTP", Toast.LENGTH_SHORT).show();
            return;
        }

        pendingOtp = otp;
        authViewModel.verifyOtp(email, otp);
    }

    private void setLoading(boolean isLoading) {
        otpInputController.setVerifying(isLoading);
        binding.btnPasteOtp.setEnabled(!isLoading);
        binding.btnEditEmail.setEnabled(!isLoading);
        binding.btnBack.setEnabled(!isLoading);

        if (isLoading) {
            binding.layoutIdleStatus.setVisibility(View.GONE);
            binding.layoutVerifiedBanner.setVisibility(View.GONE);
            binding.layoutVerifyingBanner.setVisibility(View.VISIBLE);
        } else {
            binding.layoutVerifyingBanner.setVisibility(View.GONE);
            binding.layoutIdleStatus.setVisibility(View.VISIBLE);
        }
    }

    private void showVerifiedSuccessUI() {
        binding.layoutIdleStatus.setVisibility(View.GONE);
        binding.layoutVerifyingBanner.setVisibility(View.GONE);
        binding.layoutVerifiedBanner.setVisibility(View.VISIBLE);
        otpInputController.markVerified();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (otpInputController != null) {
            otpInputController.release();
        }
        if (navigateResetRunnable != null && binding != null) {
            binding.layoutOtpBoxes.removeCallbacks(navigateResetRunnable);
        }
    }
}
