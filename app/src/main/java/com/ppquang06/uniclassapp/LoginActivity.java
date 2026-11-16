package com.ppquang06.uniclassapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.data.model.response.AuthResponse;
import com.ppquang06.uniclassapp.databinding.ActivityLoginBinding;
import com.ppquang06.uniclassapp.ui.auth.AuthViewModel;
import com.ppquang06.uniclassapp.utils.AuthUiHelper;
import com.ppquang06.uniclassapp.utils.Constants;
import com.ppquang06.uniclassapp.utils.RoleRouter;
import com.ppquang06.uniclassapp.utils.ThemeHelper;

public class LoginActivity extends AppCompatActivity {
    private ActivityLoginBinding binding;
    private AuthViewModel authViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AuthUiHelper.applySystemAndImeInsets(binding.getRoot());
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        handlePreFilledEmail();
        setupErrorClearing();
        setupListeners();
        observeViewModel();
    }

    private void handlePreFilledEmail() {
        Intent intent = getIntent();
        if (intent != null) {
            String prefilledEmail = intent.getStringExtra(Constants.EXTRA_EMAIL);
            if (prefilledEmail != null && !prefilledEmail.trim().isEmpty()) {
                binding.edtEmail.setText(prefilledEmail.trim());
                binding.edtPassword.requestFocus();
            }
        }
    }

    private void setupErrorClearing() {
        AuthUiHelper.bindClearErrorOnType(binding.edtEmail, binding.containerEmail, binding.tvErrorEmail);
        AuthUiHelper.bindClearErrorOnType(binding.edtPassword, binding.containerPassword, binding.tvErrorPassword);

        TextWatcher generalErrorClearWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.tvErrorGeneral.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        };
        binding.edtEmail.addTextChangedListener(generalErrorClearWatcher);
        binding.edtPassword.addTextChangedListener(generalErrorClearWatcher);
    }

    private void showGeneralError(String message) {
        binding.tvErrorGeneral.setText(message);
        binding.tvErrorGeneral.setVisibility(View.VISIBLE);
        AuthUiHelper.shakeView(binding.tvErrorGeneral);
    }

    private void setupListeners() {
        AuthUiHelper.bindPasswordToggle(binding.edtPassword, binding.ivTogglePassword);

        binding.edtPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                performLogin();
                return true;
            }
            return false;
        });

        binding.tvRegister.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, RegisterActivity.class)));

        binding.tvForgotPassword.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, ForgotPasswordActivity.class)));

        binding.btnLogin.setOnClickListener(v -> performLogin());
    }

    private void observeViewModel() {
        authViewModel.getLoginState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }
            if (state.isLoading()) {
                setLoading(true);
            } else if (state.isSuccess()) {
                setLoading(false);
                AuthResponse auth = state.getData();
                authViewModel.resetLoginState();
                if (RoleRouter.isValidAuthPayload(auth)) {
                    RoleRouter.completeLoginAndNavigate(
                            LoginActivity.this,
                            auth,
                            binding.cbRememberMe.isChecked(),
                            getString(R.string.nordic_login_success)
                    );
                } else {
                    showGeneralError(getString(R.string.nordic_login_error_credentials));
                }
            } else if (state.isError()) {
                setLoading(false);
                String errorMsg = state.getMessage() != null
                        ? state.getMessage()
                        : getString(R.string.nordic_login_error_credentials);
                int errorCode = state.getErrorCode();
                authViewModel.resetLoginState();

                if (errorCode == 40101) {
                    AuthUiHelper.showInlineError(
                            binding.containerPassword,
                            binding.tvErrorPassword,
                            errorMsg,
                            binding.edtPassword
                    );
                } else {
                    showGeneralError(errorMsg);
                }
            }
        });
    }

    private void performLogin() {
        String emailOrPhone = binding.edtEmail.getText() != null ? binding.edtEmail.getText().toString().trim() : "";
        String password = binding.edtPassword.getText() != null ? binding.edtPassword.getText().toString() : "";

        binding.tvErrorGeneral.setVisibility(View.GONE);

        if (TextUtils.isEmpty(emailOrPhone)) {
            AuthUiHelper.showInlineError(
                    binding.containerEmail,
                    binding.tvErrorEmail,
                    "Vui lòng nhập email hoặc số điện thoại",
                    binding.edtEmail
            );
            return;
        }

        if (TextUtils.isEmpty(password)) {
            AuthUiHelper.showInlineError(
                    binding.containerPassword,
                    binding.tvErrorPassword,
                    "Vui lòng nhập mật khẩu",
                    binding.edtPassword
            );
            return;
        }

        AuthUiHelper.clearInlineError(binding.containerEmail, binding.tvErrorEmail);
        AuthUiHelper.clearInlineError(binding.containerPassword, binding.tvErrorPassword);
        authViewModel.login(emailOrPhone, password);
    }

    private void setLoading(boolean isLoading) {
        binding.btnLogin.setEnabled(!isLoading);
        binding.edtEmail.setEnabled(!isLoading);
        binding.edtPassword.setEnabled(!isLoading);
        binding.tvBtnLoginLabel.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.ivBtnArrow.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
    }
}
