package com.ppquang06.uniclassapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.data.model.request.RegisterRequest;
import com.ppquang06.uniclassapp.data.model.request.VerifyOtpRequest;
import com.ppquang06.uniclassapp.data.model.response.AuthResponse;
import com.ppquang06.uniclassapp.databinding.ActivityRegisterOtpBinding;
import com.ppquang06.uniclassapp.ui.auth.AuthViewModel;
import com.ppquang06.uniclassapp.utils.AuthUiHelper;
import com.ppquang06.uniclassapp.utils.Constants;
import com.ppquang06.uniclassapp.utils.OtpInputController;
import com.ppquang06.uniclassapp.utils.RoleRouter;
import com.ppquang06.uniclassapp.utils.ThemeHelper;

public class VerifyOtpActivity extends AppCompatActivity {

    private ActivityRegisterOtpBinding binding;
    private AuthViewModel authViewModel;
    private OtpInputController otpInputController;

    private String email;
    private String fullName;
    private String phone;
    private String password;
    private String role;

    private boolean isResending = false;

    private static final long RESEND_INTERVAL = 60_000L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applySavedTheme(this);
        super.onCreate(savedInstanceState);

        binding = ActivityRegisterOtpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AuthUiHelper.applySystemAndImeInsets(binding.getRoot());
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        getRegistrationData();
        setupOtpController();
        setupClickListeners();
        observeViewModel();

        long remainingSec = getIntent().getLongExtra(
                Constants.EXTRA_REMAINING_COOLDOWN,
                getIntent().getLongExtra("remaining_cooldown", 60)
        );
        otpInputController.startResendCountdown(Math.max(1, remainingSec) * 1000L);
    }

    private String getExtraWithFallback(String primaryKey, String fallbackKey) {
        String value = getIntent().getStringExtra(primaryKey);
        return value != null ? value : getIntent().getStringExtra(fallbackKey);
    }

    private void getRegistrationData() {
        email = getExtraWithFallback(Constants.EXTRA_EMAIL, "email");
        fullName = getExtraWithFallback(Constants.EXTRA_FULL_NAME, "fullName");
        phone = getExtraWithFallback(Constants.EXTRA_PHONE, "phone");
        password = getExtraWithFallback(Constants.EXTRA_PASSWORD, "password");
        role = getExtraWithFallback(Constants.EXTRA_ROLE, "role");

        if (email == null || email.trim().isEmpty()
                || fullName == null || password == null || role == null) {
            Toast.makeText(this, "Thiếu thông tin đăng ký. Vui lòng đăng ký lại.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        binding.tvRecipientEmail.setText(email);
    }

    private void setupOtpController() {
        EditText[] otpInputs = new EditText[]{
                binding.etOtp1,
                binding.etOtp2,
                binding.etOtp3,
                binding.etOtp4,
                binding.etOtp5,
                binding.etOtp6
        };
        otpInputController = new OtpInputController(
                this,
                otpInputs,
                binding.tvResendTimer,
                this::verifyOtp
        );
    }

    private void setupClickListeners() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnEditEmail.setOnClickListener(v -> finish());
        binding.tvResendTimer.setOnClickListener(v -> resendOtp());
        binding.btnPasteOtp.setOnClickListener(v -> otpInputController.pasteFromClipboard());
    }

    private void observeViewModel() {
        authViewModel.getVerifyOtpState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }

            if (state.isLoading()) {
                setVerifyLoading(true);
            } else if (state.isSuccess()) {
                otpInputController.setVerifying(false);
                authViewModel.resetVerifyOtpState();
                showVerifiedSuccessUI();

                if (password != null && !password.trim().isEmpty()) {
                    authViewModel.login(email, password);
                } else {
                    Toast.makeText(this, "Xác thực thành công! Tài khoản đã được tạo.", Toast.LENGTH_LONG).show();
                    navigateToLoginFallback();
                }
            } else if (state.isError()) {
                setVerifyLoading(false);

                String error = state.getMessage() != null
                        ? state.getMessage()
                        : "Xác thực OTP thất bại";

                authViewModel.resetVerifyOtpState();
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                AuthUiHelper.shakeView(binding.layoutOtpBoxes);
                otpInputController.clearOtpInputs();
            }
        });

        authViewModel.getSendOtpState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }

            if (state.isLoading()) {
                isResending = true;
                binding.tvResendTimer.setEnabled(false);
            } else if (state.isSuccess()) {
                isResending = false;
                authViewModel.resetSendOtpState();
                Toast.makeText(this, "Mã OTP mới đã được gửi đến email.", Toast.LENGTH_SHORT).show();
                otpInputController.clearOtpInputs();
                otpInputController.startResendCountdown(RESEND_INTERVAL);
            } else if (state.isError()) {
                isResending = false;
                String error = state.getMessage() != null ? state.getMessage() : "Không thể gửi lại OTP";
                authViewModel.resetSendOtpState();
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                binding.tvResendTimer.setEnabled(true);
                binding.tvResendTimer.setText(R.string.nordic_otp_resend_now);
            }
        });

        authViewModel.getLoginState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }
            if (state.isLoading()) {
                binding.tvVerifyingStatus.setText("Đang đăng nhập vào hệ thống...");
            } else if (state.isSuccess()) {
                setVerifyLoading(false);
                AuthResponse auth = state.getData();
                authViewModel.resetLoginState();
                if (RoleRouter.isValidAuthPayload(auth)) {
                    RoleRouter.completeLoginAndNavigate(
                            VerifyOtpActivity.this,
                            auth,
                            true,
                            "Đăng ký thành công! Chào mừng"
                    );
                } else {
                    navigateToLoginFallback();
                }
            } else if (state.isError()) {
                setVerifyLoading(false);
                authViewModel.resetLoginState();
                Toast.makeText(VerifyOtpActivity.this, "Đăng ký thành công! Vui lòng đăng nhập để tiếp tục.", Toast.LENGTH_LONG).show();
                navigateToLoginFallback();
            }
        });
    }

    private void verifyOtp(String otpCode) {
        if (otpInputController.isVerifying()) return;

        if (otpCode == null || otpCode.length() != 6) {
            Toast.makeText(this, "Vui lòng nhập đầy đủ 6 chữ số OTP", Toast.LENGTH_SHORT).show();
            return;
        }

        VerifyOtpRequest request = new VerifyOtpRequest(email, otpCode, "REGISTER");
        authViewModel.verifyOtp(request);
    }

    private void resendOtp() {
        if (isResending || otpInputController.isVerifying()) return;

        String roleToSend = role != null ? role : "ROLE_STUDENT";
        RegisterRequest request = new RegisterRequest(
                email,
                password,
                fullName,
                TextUtils.isEmpty(phone) ? null : phone,
                roleToSend
        );
        authViewModel.sendOtp(request);
    }

    private void setVerifyLoading(boolean isLoading) {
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

    private void navigateToLoginFallback() {
        Intent intent = new Intent(VerifyOtpActivity.this, LoginActivity.class);
        intent.putExtra(Constants.EXTRA_EMAIL, email);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (otpInputController != null) {
            otpInputController.release();
        }
    }
}
