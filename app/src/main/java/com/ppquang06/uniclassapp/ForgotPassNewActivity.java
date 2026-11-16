package com.ppquang06.uniclassapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.databinding.ActivityForgotPassNewBinding;
import com.ppquang06.uniclassapp.ui.auth.AuthViewModel;
import com.ppquang06.uniclassapp.utils.AuthUiHelper;
import com.ppquang06.uniclassapp.utils.Constants;
import com.ppquang06.uniclassapp.utils.ThemeHelper;

public class ForgotPassNewActivity extends AppCompatActivity {
    private ActivityForgotPassNewBinding binding;
    private AuthViewModel authViewModel;
    private String email = "";
    private String otp = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPassNewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AuthUiHelper.applySystemAndImeInsets(binding.getRoot());
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        email = getIntent().getStringExtra(Constants.EXTRA_EMAIL);
        otp = getIntent().getStringExtra(Constants.EXTRA_OTP);
        if (email == null) email = "";
        if (otp == null) otp = "";

        binding.btnBack.setOnClickListener(v -> finish());
        AuthUiHelper.bindPasswordToggle(binding.edtNewPassword, binding.ivToggleNewPassword);
        AuthUiHelper.bindPasswordToggle(binding.edtConfirmPassword, binding.ivToggleConfirmPassword);
        setupLivePasswordValidation();
        AuthUiHelper.bindClearErrorOnType(binding.edtNewPassword, binding.containerNewPassword, binding.tvErrorNewPassword);
        AuthUiHelper.bindClearErrorOnType(binding.edtConfirmPassword, binding.containerConfirmPassword, binding.tvErrorConfirmPassword);
        binding.btnResetPassword.setOnClickListener(v -> performResetPassword());
        observeViewModel();
    }

    private void setupLivePasswordValidation() {
        binding.edtNewPassword.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                AuthUiHelper.updatePasswordSecurityChips(
                        ForgotPassNewActivity.this,
                        s,
                        binding.chipRuleMinLength,
                        binding.chipRuleUppercase,
                        binding.chipRuleLowercase,
                        binding.chipRuleDigit,
                        binding.chipRuleSpecial
                );
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void observeViewModel() {
        authViewModel.getResetPasswordState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }
            if (state.isLoading()) {
                setLoading(true);
            } else if (state.isSuccess()) {
                setLoading(false);
                authViewModel.resetResetPasswordState();
                Toast.makeText(ForgotPassNewActivity.this, "Đã cập nhật mật khẩu mới thành công!", Toast.LENGTH_SHORT).show();

                Intent intent = new Intent(ForgotPassNewActivity.this, LoginActivity.class);
                intent.putExtra(Constants.EXTRA_EMAIL, email);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            } else if (state.isError()) {
                setLoading(false);
                String errorMsg = state.getMessage() != null ? state.getMessage() : "Đặt lại mật khẩu thất bại";
                authViewModel.resetResetPasswordState();
                AuthUiHelper.showInlineError(binding.containerNewPassword, binding.tvErrorNewPassword, errorMsg, binding.edtNewPassword);
            }
        });
    }

    private void performResetPassword() {
        String newPassword = binding.edtNewPassword.getText() != null ? binding.edtNewPassword.getText().toString() : "";
        String confirmPassword = binding.edtConfirmPassword.getText() != null ? binding.edtConfirmPassword.getText().toString() : "";

        if (TextUtils.isEmpty(newPassword)) {
            AuthUiHelper.showInlineError(binding.containerNewPassword, binding.tvErrorNewPassword, "Vui lòng nhập mật khẩu mới", binding.edtNewPassword);
            return;
        }

        if (!AuthUiHelper.isPasswordValid(newPassword)) {
            AuthUiHelper.showInlineError(binding.containerNewPassword, binding.tvErrorNewPassword, "Mật khẩu chưa đáp ứng đầy đủ yêu cầu bảo mật", binding.edtNewPassword);
            return;
        }

        if (TextUtils.isEmpty(confirmPassword)) {
            AuthUiHelper.showInlineError(binding.containerConfirmPassword, binding.tvErrorConfirmPassword, "Vui lòng xác nhận lại mật khẩu", binding.edtConfirmPassword);
            return;
        }

        if (!AuthUiHelper.doPasswordsMatch(newPassword, confirmPassword)) {
            AuthUiHelper.showInlineError(binding.containerConfirmPassword, binding.tvErrorConfirmPassword, "Mật khẩu xác nhận không khớp", binding.edtConfirmPassword);
            return;
        }

        authViewModel.resetPassword(email, otp, newPassword);
    }

    private void setLoading(boolean isLoading) {
        binding.btnResetPassword.setEnabled(!isLoading);
        binding.edtNewPassword.setEnabled(!isLoading);
        binding.edtConfirmPassword.setEnabled(!isLoading);
        binding.btnBack.setEnabled(!isLoading);
        binding.tvBtnResetLabel.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.ivBtnResetArrow.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
    }
}
