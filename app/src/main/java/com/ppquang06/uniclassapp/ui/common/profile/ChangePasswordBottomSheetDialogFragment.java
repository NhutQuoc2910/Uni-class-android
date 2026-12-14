package com.ppquang06.uniclassapp.ui.common.profile;

import android.content.DialogInterface;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.ChangePasswordOtpResponse;
import com.ppquang06.uniclassapp.databinding.DialogChangePasswordBottomSheetBinding;
import com.ppquang06.uniclassapp.ui.common.BaseBottomSheetDialogFragment;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.utils.AuthUiHelper;

public class ChangePasswordBottomSheetDialogFragment extends BaseBottomSheetDialogFragment {

    private final Runnable refreshOtpControls = this::render;
    private DialogChangePasswordBottomSheetBinding binding;
    private ProfileViewModel profileViewModel;
    private PasswordOtpChallenge challenge;
    private boolean closing;

    public static ChangePasswordBottomSheetDialogFragment newInstance() {
        return new ChangePasswordBottomSheetDialogFragment();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = DialogChangePasswordBottomSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        closing = false;
        profileViewModel = new ViewModelProvider(this).get(ProfileViewModel.class);

        binding.btnCancel.setOnClickListener(v -> {
            if (profileViewModel.isPasswordConfirmationPending()) return;
            closeForm();
            dismiss();
        });
        binding.btnSubmitChangePassword.setOnClickListener(v -> submit());
        binding.btnResendPasswordOtp.setOnClickListener(v -> resendOtp());

        TextWatcher clearErrorsOnEdit = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!closing) clearErrors();
            }
        };
        binding.etCurrentPassword.addTextChangedListener(clearErrorsOnEdit);
        binding.etNewPassword.addTextChangedListener(clearErrorsOnEdit);
        binding.etConfirmPassword.addTextChangedListener(clearErrorsOnEdit);
        binding.etPasswordOtp.addTextChangedListener(clearErrorsOnEdit);

        profileViewModel.getPasswordOtpState().observe(getViewLifecycleOwner(), this::onOtpStateChanged);
        profileViewModel.getChangePasswordState().observe(getViewLifecycleOwner(), this::onConfirmationStateChanged);
    }

    private void onOtpStateChanged(UiState<ChangePasswordOtpResponse> state) {
        if (closing) return;
        if (state.isSuccess()) {
            ChangePasswordOtpResponse data = state.getData();
            if (data != null && !TextUtils.isEmpty(data.getMaskedEmail()) && data.getExpiresInSeconds() > 0) {
                challenge = new PasswordOtpChallenge(data, profileViewModel.getPasswordOtpReceivedAt());
                binding.etPasswordOtp.setText(null);
            } else {
                showFormError(getString(R.string.change_pass_otp_error_send));
            }
        } else if (state.isError()) {
            showServerError(state, R.string.change_pass_otp_error_send);
        }
        render();
    }

    private void onConfirmationStateChanged(UiState<Void> state) {
        if (closing) return;
        if (state.isSuccess()) {
            closeForm();
            Toast.makeText(requireContext(), R.string.change_pass_success, Toast.LENGTH_SHORT).show();
            dismiss();
            return;
        }
        if (state.isError()) showServerError(state, R.string.change_pass_error_generic);
        render();
    }

    private void showServerError(UiState<?> state, int fallbackMessage) {
        String message = TextUtils.isEmpty(state.getMessage()) ? getString(fallbackMessage) : state.getMessage();
        switch (state.getErrorCode()) {
            case 40006:
                binding.tilCurrentPassword.setError(message);
                break;
            case 40007:
                binding.tilNewPassword.setError(message);
                break;
            case 40004:
            case 40005:
            case 40019:
            case 40022:
                if (challenge != null) challenge.invalidate();
                showOtpError(message);
                break;
            case 40003:
                showOtpError(message);
                break;
            default:
                showFormError(message);
        }
    }

    private void showOtpError(String message) {
        if (challenge != null) binding.tilPasswordOtp.setError(message);
        else showFormError(message);
    }

    private void showFormError(String message) {
        binding.tvPasswordError.setText(message);
        binding.tvPasswordError.setVisibility(View.VISIBLE);
    }

    private void clearErrors() {
        binding.tilCurrentPassword.setError(null);
        binding.tilNewPassword.setError(null);
        binding.tilConfirmPassword.setError(null);
        binding.tilPasswordOtp.setError(null);
        binding.tvPasswordError.setVisibility(View.GONE);
    }

    private void submit() {
        if (closing || profileViewModel.isPasswordRequestPending()) return;
        clearErrors();
        String current = input(binding.etCurrentPassword);
        String replacement = input(binding.etNewPassword);
        if (!validatePasswords(current, replacement)) return;

        if (challenge == null) {
            profileViewModel.requestPasswordOtp(current);
            return;
        }
        if (challenge.isExpired(SystemClock.elapsedRealtime())) {
            render();
            return;
        }
        String otp = input(binding.etPasswordOtp);
        if (!ProfileViewModel.isValidPasswordOtp(otp)) {
            binding.tilPasswordOtp.setError(getString(R.string.change_pass_otp_error_format));
            return;
        }
        profileViewModel.changePassword(current, replacement, otp);
    }

    private void resendOtp() {
        if (closing || profileViewModel.isPasswordRequestPending() || challenge == null
                || challenge.resendSecondsLeft(SystemClock.elapsedRealtime()) > 0) return;
        clearErrors();
        String current = input(binding.etCurrentPassword);
        if (validateCurrentPassword(current)) profileViewModel.requestPasswordOtp(current);
    }

    private boolean validatePasswords(String current, String replacement) {
        if (!validateCurrentPassword(current)) return false;
        if (!AuthUiHelper.isPasswordValid(replacement)) {
            binding.tilNewPassword.setError(getString(R.string.change_pass_error_new_format));
            return false;
        }
        if (replacement.equals(current)) {
            binding.tilNewPassword.setError(getString(R.string.change_pass_error_same_as_old));
            return false;
        }
        if (!replacement.equals(input(binding.etConfirmPassword))) {
            binding.tilConfirmPassword.setError(getString(R.string.change_pass_error_confirm_mismatch));
            return false;
        }
        return true;
    }

    private boolean validateCurrentPassword(String current) {
        if (!current.isEmpty()) return true;
        binding.tilCurrentPassword.setError(getString(R.string.change_pass_error_current_empty));
        return false;
    }

    private void render() {
        if (binding == null || closing) return;
        binding.getRoot().removeCallbacks(refreshOtpControls);
        boolean busy = profileViewModel.isPasswordRequestPending();
        boolean confirming = profileViewModel.isPasswordConfirmationPending();
        setCancelable(!confirming);
        binding.btnCancel.setEnabled(!confirming);
        boolean codeRequested = challenge != null;
        long now = SystemClock.elapsedRealtime();
        boolean expired = codeRequested && challenge.isExpired(now);
        binding.pbLoading.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.etCurrentPassword.setEnabled(!busy);
        binding.etNewPassword.setEnabled(!busy);
        binding.etConfirmPassword.setEnabled(!busy);
        binding.etPasswordOtp.setEnabled(!busy && !expired);
        binding.tilPasswordOtp.setVisibility(codeRequested ? View.VISIBLE : View.GONE);
        binding.tvPasswordOtpStatus.setVisibility(codeRequested ? View.VISIBLE : View.GONE);
        binding.btnResendPasswordOtp.setVisibility(codeRequested ? View.VISIBLE : View.GONE);
        binding.btnSubmitChangePassword.setEnabled(!busy && !expired);
        binding.btnSubmitChangePassword.setText(codeRequested ? R.string.change_pass_btn_submit : R.string.change_pass_otp_send);

        if (!codeRequested) return;
        String status = expired
                ? getString(R.string.change_pass_otp_expired)
                : getString(R.string.change_pass_otp_sent, challenge.getMaskedEmail());
        if (!TextUtils.equals(status, binding.tvPasswordOtpStatus.getText())) {
            binding.tvPasswordOtpStatus.setText(status);
        }
        long resendSeconds = challenge.resendSecondsLeft(now);
        binding.btnResendPasswordOtp.setText(resendSeconds == 0
                ? getString(R.string.nordic_otp_resend_now)
                : getString(R.string.nordic_otp_resend_format, resendSeconds));
        binding.btnResendPasswordOtp.setEnabled(!busy && resendSeconds == 0);

        long delay = resendSeconds > 0 ? 1000L : challenge.expiryMillisLeft(now);
        if (delay > 0) binding.getRoot().postDelayed(refreshOtpControls, delay);
    }

    private static String input(EditText field) {
        Editable text = field.getText();
        return text == null ? "" : text.toString();
    }

    @Override
    public void onStart() {
        super.onStart();
        render();
    }

    @Override
    public void onStop() {
        if (binding != null) binding.getRoot().removeCallbacks(refreshOtpControls);
        super.onStop();
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        closeForm();
        super.onDismiss(dialog);
    }

    @Override
    public void onDestroyView() {
        closeForm();
        super.onDestroyView();
        binding = null;
    }

    private void closeForm() {
        if (binding == null || closing) return;
        closing = true;
        binding.getRoot().removeCallbacks(refreshOtpControls);
        profileViewModel.closePasswordForm();
        challenge = null;
        binding.etCurrentPassword.setText(null);
        binding.etNewPassword.setText(null);
        binding.etConfirmPassword.setText(null);
        binding.etPasswordOtp.setText(null);
    }
}
