package com.ppquang06.uniclassapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.databinding.ActivityForgotPasswordBinding;
import com.ppquang06.uniclassapp.ui.auth.AuthViewModel;
import com.ppquang06.uniclassapp.utils.AuthUiHelper;
import com.ppquang06.uniclassapp.utils.Constants;
import com.ppquang06.uniclassapp.utils.ThemeHelper;

public class ForgotPasswordActivity extends AppCompatActivity {
    private ActivityForgotPasswordBinding binding;
    private AuthViewModel authViewModel;
    private String pendingEmail = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AuthUiHelper.applySystemAndImeInsets(binding.getRoot());
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        AuthUiHelper.bindClearErrorOnType(binding.edtEmail, binding.containerEmail, binding.tvErrorEmail);
        setupListeners();
        observeViewModel();
    }

    private void setupListeners() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvBackToLogin.setOnClickListener(v -> finish());
        binding.btnSendOTP.setOnClickListener(v -> performSendOtp());
    }

    private void observeViewModel() {
        authViewModel.getForgotPasswordState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }
            if (state.isLoading()) {
                setLoading(true);
            } else if (state.isSuccess()) {
                setLoading(false);
                authViewModel.resetForgotPasswordState();
                Toast.makeText(ForgotPasswordActivity.this, "Mã OTP đã được gửi đến email của bạn!", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(ForgotPasswordActivity.this, ForgotPassOTPActivity.class);
                intent.putExtra(Constants.EXTRA_EMAIL, pendingEmail);
                startActivity(intent);
            } else if (state.isError()) {
                setLoading(false);
                String errorMsg = state.getMessage() != null ? state.getMessage() : "Gửi mã OTP thất bại";
                authViewModel.resetForgotPasswordState();
                AuthUiHelper.showInlineError(binding.containerEmail, binding.tvErrorEmail, errorMsg, binding.edtEmail);
            }
        });
    }

    private void performSendOtp() {
        String email = binding.edtEmail.getText() != null ? binding.edtEmail.getText().toString().trim() : "";

        if (TextUtils.isEmpty(email)) {
            AuthUiHelper.showInlineError(binding.containerEmail, binding.tvErrorEmail, "Vui lòng nhập địa chỉ email", binding.edtEmail);
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            AuthUiHelper.showInlineError(binding.containerEmail, binding.tvErrorEmail, "Địa chỉ email không hợp lệ", binding.edtEmail);
            return;
        }

        AuthUiHelper.clearInlineError(binding.containerEmail, binding.tvErrorEmail);
        pendingEmail = email;
        authViewModel.forgotPassword(email);
    }

    private void setLoading(boolean isLoading) {
        binding.btnSendOTP.setEnabled(!isLoading);
        binding.edtEmail.setEnabled(!isLoading);
        binding.btnBack.setEnabled(!isLoading);
        binding.tvBtnSendOtpLabel.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.ivBtnSendOtpArrow.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
    }
}
