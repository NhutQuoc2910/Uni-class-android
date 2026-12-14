package com.ppquang06.uniclassapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.data.model.request.RegisterRequest;
import com.ppquang06.uniclassapp.data.model.response.AcademicUnit;
import com.ppquang06.uniclassapp.databinding.ActivityRegisterBinding;
import com.ppquang06.uniclassapp.databinding.DialogRegistrationUnitsBinding;
import com.ppquang06.uniclassapp.ui.auth.AuthViewModel;
import com.ppquang06.uniclassapp.ui.auth.RegistrationUnitSelection;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.utils.AuthUiHelper;
import com.ppquang06.uniclassapp.utils.Constants;
import com.ppquang06.uniclassapp.utils.ThemeHelper;

import java.util.List;

public class RegisterActivity extends AppCompatActivity {
    private static final int STEP_ROLE = 1;
    private static final int STEP_FORM = 2;
    private static final String STUDENT = "ROLE_STUDENT";
    private static final String LECTURER = "ROLE_LECTURER";

    private ActivityRegisterBinding binding;
    private AuthViewModel authViewModel;
    private int currentStep = STEP_ROLE;
    private String selectedRole = STUDENT;
    private RegistrationUnitSelection unitSelection;
    private LiveData<UiState<List<AcademicUnit>>> catalog;
    private String pickerQuery;
    private AlertDialog unitDialog;

    // Cache full registration signature so cooldown reuse only applies if no field was edited
    private String lastRegistrationSignature = null;
    private long lastOtpSentTimestampMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AuthUiHelper.applySystemAndImeInsets(binding.getRoot());
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        if (savedInstanceState != null) {
            selectedRole = savedInstanceState.getString("role", STUDENT);
            currentStep = savedInstanceState.getInt("step", STEP_ROLE);
            lastRegistrationSignature = savedInstanceState.getString("otpSignature");
            lastOtpSentTimestampMs = savedInstanceState.getLong("otpSentAt");
            pickerQuery = savedInstanceState.getString("unitQuery");
        }
        unitSelection = new RegistrationUnitSelection(savedInstanceState == null
                ? null : savedInstanceState.getString("selectedUnit"));
        if (savedInstanceState != null) unitSelection.setError(savedInstanceState.getString("unitError"));
        binding.selectUnit.setOnClickListener(v -> {
            if (catalog != null && catalog.getValue() != null && catalog.getValue().isSuccess() && unitSelection.hasCatalog()) openUnitDialog(""); else loadUnits(true);
        });
        binding.retryUnits.setOnClickListener(v -> loadUnits(true));
        setupBackNavigation();
        setupRoleSelection();
        setupStepNavigation();
        setupPasswordToggles();
        setupLivePasswordValidation();
        setupErrorClearing();
        observeViewModel();

        showStep(currentStep);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("role", selectedRole);
        out.putInt("step", currentStep);
        out.putString("selectedUnit", unitSelection.savedKey());
        out.putString("unitError", unitSelection.error());
        out.putString("unitQuery", pickerQuery);
        out.putString("otpSignature", lastRegistrationSignature);
        out.putLong("otpSentAt", lastOtpSentTimestampMs);
    }

    private void setupBackNavigation() {
        binding.btnBack.setOnClickListener(v -> handleBackAction());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackAction();
            }
        });
    }

    private void handleBackAction() {
        if (authViewModel.getSendOtpState().getValue().isLoading()) return;
        if (currentStep == STEP_FORM) {
            showStep(STEP_ROLE);
        } else {
            finish();
        }
    }

    private void showStep(int step) {
        currentStep = step;
        if (step == STEP_ROLE) {
            binding.layoutStep1Role.setVisibility(View.VISIBLE);
            binding.layoutStep2Form.setVisibility(View.GONE);
            binding.tvStepTitle.setText(R.string.register_title);
            binding.tvStepBadge.setText(R.string.nordic_reg_step1_badge);
            binding.viewSegment1.setBackgroundResource(R.drawable.bg_nordic_segment_active);
            binding.viewSegment2.setBackgroundResource(R.drawable.bg_nordic_segment_idle);
        } else {
            binding.layoutStep1Role.setVisibility(View.GONE);
            binding.layoutStep2Form.setVisibility(View.VISIBLE);
            binding.tvStepTitle.setText(R.string.nordic_reg_step2_title);
            binding.tvStepBadge.setText(R.string.nordic_reg_step2_badge);
            binding.viewSegment1.setBackgroundResource(R.drawable.bg_nordic_segment_active);
            binding.viewSegment2.setBackgroundResource(R.drawable.bg_nordic_segment_active);
            binding.tvSelectedRolePill.setText(STUDENT.equals(selectedRole) ? R.string.role_student : R.string.role_lecturer);
            loadUnits(false);
        }
    }

    private void setupStepNavigation() {
        binding.btnContinueRole.setOnClickListener(v -> showStep(STEP_FORM));
        binding.btnChangeRole.setOnClickListener(v -> showStep(STEP_ROLE));
        binding.tvLogin.setOnClickListener(v -> {
            startActivity(new Intent(RegisterActivity.this, LoginActivity.class));
            finish();
        });
        binding.btnRegister.setOnClickListener(v -> performRegister());
    }

    private void setupRoleSelection() {
        binding.cardStudent.setOnClickListener(v -> selectRole(STUDENT));
        binding.cardLecturer.setOnClickListener(v -> selectRole(LECTURER));
        selectRole(selectedRole);
    }

    private void selectRole(String role) {
        if (!role.equals(selectedRole)) {
            if (catalog != null) catalog.removeObservers(this);
            catalog = null;
            unitSelection = new RegistrationUnitSelection(null);
            pickerQuery = null;
        }
        selectedRole = role;
        boolean isStudent = STUDENT.equals(role);
        binding.unitLabel.setText(isStudent ? R.string.registration_unit_major : R.string.registration_unit_department);

        if (isStudent) {
            binding.cardStudent.setBackgroundResource(R.drawable.bg_nordic_role_card_selected);
            binding.flStudentIcon.setBackgroundResource(R.drawable.bg_nordic_secondary_btn);
            binding.ivStudentRadio.setImageResource(R.drawable.ic_check_circle);
            binding.ivStudentRadio.setColorFilter(ContextCompat.getColor(this, R.color.nordic_midnight_slate));

            binding.cardLecturer.setBackgroundResource(R.drawable.bg_nordic_role_card_idle);
            binding.flLecturerIcon.setBackgroundResource(R.drawable.bg_nordic_feature_chip);
            binding.ivLecturerRadio.setImageResource(R.drawable.bg_step_circle_inactive);
            binding.ivLecturerRadio.clearColorFilter();

            binding.tvBtnContinueRoleLabel.setText(R.string.nordic_reg_step1_continue_student);
        } else {
            binding.cardLecturer.setBackgroundResource(R.drawable.bg_nordic_role_card_selected);
            binding.flLecturerIcon.setBackgroundResource(R.drawable.bg_nordic_secondary_btn);
            binding.ivLecturerRadio.setImageResource(R.drawable.ic_check_circle);
            binding.ivLecturerRadio.setColorFilter(ContextCompat.getColor(this, R.color.nordic_midnight_slate));

            binding.cardStudent.setBackgroundResource(R.drawable.bg_nordic_role_card_idle);
            binding.flStudentIcon.setBackgroundResource(R.drawable.bg_nordic_feature_chip);
            binding.ivStudentRadio.setImageResource(R.drawable.bg_step_circle_inactive);
            binding.ivStudentRadio.clearColorFilter();

            binding.tvBtnContinueRoleLabel.setText(R.string.nordic_reg_step1_continue_lecturer);
        }
    }

    private void loadUnits(boolean reload) {
        if (catalog != null) catalog.removeObservers(this);
        catalog = authViewModel.academicUnits(selectedRole, reload);
        catalog.observe(this, state -> {
            boolean available = state.isSuccess() && state.getData() != null && !state.getData().isEmpty();
            binding.selectUnit.setEnabled(!state.isLoading());
            binding.btnRegister.setEnabled(available && unitSelection.selected() != null && !authViewModel.getSendOtpState().getValue().isLoading());
            binding.retryUnits.setVisibility(!available && !state.isLoading() ? View.VISIBLE : View.GONE);
            if (available) {
                unitSelection.setCatalog(state.getData());
                showSelectedUnit();
                if (pickerQuery != null && unitDialog == null) openUnitDialog(pickerQuery);
            } else {
                binding.selectUnit.setText(state.isLoading() ? R.string.registration_unit_loading : R.string.registration_unit_retry);
                showUnitInfo(state.isLoading() ? getString(R.string.registration_unit_loading)
                        : getString(R.string.registration_unit_unavailable) + " " + (state.getMessage() == null ? "" : state.getMessage()));
            }
        });
    }

    private void showSelectedUnit() {
        AcademicUnit unit = unitSelection.selected();
        binding.selectUnit.setError(null);
        binding.selectUnit.setText(unit == null ? getString(R.string.registration_unit_select) : unit.getName());
        binding.btnRegister.setEnabled(unit != null && !authViewModel.getSendOtpState().getValue().isLoading());
        boolean hasFaculty = STUDENT.equals(selectedRole) && unit != null && !TextUtils.isEmpty(unit.getFacultyName());
        showUnitInfo(hasFaculty ? getString(R.string.registration_unit_faculty, unit.getFacultyName())
                : unit == null ? getString(R.string.registration_unit_required)
                : getString(R.string.registration_unit_selected));
    }

    private void showUnitInfo(String fallback) {
        binding.unitInfo.setVisibility(View.VISIBLE);
        binding.unitInfo.setText(unitSelection.error() == null ? fallback : unitSelection.error());
    }

    private void openUnitDialog(String initialQuery) {
        DialogRegistrationUnitsBinding picker = DialogRegistrationUnitsBinding.inflate(getLayoutInflater());
        ArrayAdapter<AcademicUnit> adapter = new ArrayAdapter<>(this, R.layout.item_registration_unit,
                unitSelection.filter(initialQuery));
        picker.units.setAdapter(adapter);
        picker.units.setEmptyView(picker.empty);
        pickerQuery = initialQuery;
        picker.query.setText(initialQuery);
        picker.query.setSelection(initialQuery.length());
        picker.query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                pickerQuery = s.toString();
                adapter.clear();
                adapter.addAll(unitSelection.filter(pickerQuery));
            }
        });
        unitDialog = new AlertDialog.Builder(this)
                .setTitle(binding.unitLabel.getText())
                .setView(picker.getRoot())
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        picker.units.setOnItemClickListener((parent, view, position, id) -> {
            unitSelection.select(adapter.getItem(position).getKey());
            showSelectedUnit();
            unitDialog.dismiss();
        });
        unitDialog.setOnDismissListener(dialog -> {
            pickerQuery = null;
            unitDialog = null;
        });
        unitDialog.show();
    }

    @Override
    protected void onDestroy() {
        if (unitDialog != null) unitDialog.dismiss();
        super.onDestroy();
    }

    private void setupPasswordToggles() {
        AuthUiHelper.bindPasswordToggle(binding.edtPassword, binding.ivTogglePassword);
        AuthUiHelper.bindPasswordToggle(binding.edtConfirmPassword, binding.ivToggleConfirmPassword);
    }

    private void setupLivePasswordValidation() {
        binding.edtPassword.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                AuthUiHelper.updatePasswordSecurityChips(
                        RegisterActivity.this,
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

    private void setupErrorClearing() {
        AuthUiHelper.bindClearErrorOnType(binding.edtFullName, binding.containerFullName, binding.tvErrorFullName);
        AuthUiHelper.bindClearErrorOnType(binding.edtEmail, binding.containerEmail, binding.tvErrorEmail);
        AuthUiHelper.bindClearErrorOnType(binding.edtPhone, binding.containerPhone, binding.tvErrorPhone);
        AuthUiHelper.bindClearErrorOnType(binding.edtPassword, binding.containerPassword, binding.tvErrorPassword);
        AuthUiHelper.bindClearErrorOnType(binding.edtConfirmPassword, binding.containerConfirmPassword, binding.tvErrorConfirmPassword);
    }

    private void observeViewModel() {
        authViewModel.getSendOtpState().observe(this, state -> {
            if (state == null || state.isIdle()) {
                return;
            }
            if (state.isLoading()) {
                setLoading(true);
            } else if (state.isSuccess()) {
                setLoading(false);
                authViewModel.resetSendOtpState();

                RegisterRequest sent = authViewModel.getLastSubmittedRegistration();
                lastRegistrationSignature = signature(sent);
                lastOtpSentTimestampMs = System.currentTimeMillis();
                Toast.makeText(RegisterActivity.this, "Mã OTP đã được gửi đến email của bạn!", Toast.LENGTH_SHORT).show();
                navigateToVerifyOtp(sent, AuthUiHelper.OTP_COOLDOWN_MS / 1000);
            } else if (state.isError()) {
                setLoading(false);
                String errorMsg = state.getMessage() != null ? state.getMessage() : "Gửi mã OTP thất bại";
                int errorCode = state.getErrorCode();
                authViewModel.resetSendOtpState();

                if (errorMsg.toLowerCase(java.util.Locale.ROOT).contains("ngành") || errorMsg.toLowerCase(java.util.Locale.ROOT).contains("đơn vị")) {
                    unitSelection.setError(errorMsg);
                    showUnitInfo(errorMsg);
                    binding.getRoot().smoothScrollTo(0, binding.selectUnit.getTop());
                    binding.selectUnit.requestFocus();
                    loadUnits(true);
                } else if (errorCode == 40002 || errorMsg.toLowerCase().contains("điện thoại")) {
                    AuthUiHelper.showInlineError(binding.containerPhone, binding.tvErrorPhone, errorMsg, binding.edtPhone);
                } else {
                    AuthUiHelper.showInlineError(binding.containerEmail, binding.tvErrorEmail, errorMsg, binding.edtEmail);
                }
            }
        });
    }

    private void performRegister() {
        String fullName = binding.edtFullName.getText() != null ? binding.edtFullName.getText().toString().trim() : "";
        String email = binding.edtEmail.getText() != null ? binding.edtEmail.getText().toString().trim() : "";
        String phone = binding.edtPhone.getText() != null ? binding.edtPhone.getText().toString().trim() : "";
        String password = binding.edtPassword.getText() != null ? binding.edtPassword.getText().toString() : "";
        String confirmPassword = binding.edtConfirmPassword.getText() != null ? binding.edtConfirmPassword.getText().toString() : "";

        if (!binding.selectUnit.isEnabled() || unitSelection.selected() == null) {
            binding.selectUnit.setError(getString(R.string.registration_unit_required));
            binding.getRoot().smoothScrollTo(0, 0);
            showUnitInfo(getString(R.string.registration_unit_required));
            if (catalog != null && catalog.getValue() != null && catalog.getValue().isSuccess() && unitSelection.hasCatalog()) openUnitDialog(""); else loadUnits(true);
            return;
        }

        if (TextUtils.isEmpty(fullName)) {
            AuthUiHelper.showInlineError(binding.containerFullName, binding.tvErrorFullName, "Vui lòng nhập họ và tên", binding.edtFullName);
            return;
        }

        if (TextUtils.isEmpty(email)) {
            AuthUiHelper.showInlineError(binding.containerEmail, binding.tvErrorEmail, "Vui lòng nhập email", binding.edtEmail);
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            AuthUiHelper.showInlineError(binding.containerEmail, binding.tvErrorEmail, "Email không hợp lệ", binding.edtEmail);
            return;
        }

        if (!TextUtils.isEmpty(phone) && !phone.matches("^\\+?[0-9]{9,15}$")) {
            AuthUiHelper.showInlineError(binding.containerPhone, binding.tvErrorPhone, "Số điện thoại không hợp lệ", binding.edtPhone);
            return;
        }

        if (!AuthUiHelper.isPasswordValid(password)) {
            AuthUiHelper.showInlineError(binding.containerPassword, binding.tvErrorPassword, "Mật khẩu chưa đáp ứng đầy đủ yêu cầu bảo mật", binding.edtPassword);
            return;
        }

        if (TextUtils.isEmpty(confirmPassword)) {
            AuthUiHelper.showInlineError(binding.containerConfirmPassword, binding.tvErrorConfirmPassword, "Vui lòng xác nhận mật khẩu", binding.edtConfirmPassword);
            return;
        }

        if (!AuthUiHelper.doPasswordsMatch(password, confirmPassword)) {
            AuthUiHelper.showInlineError(binding.containerConfirmPassword, binding.tvErrorConfirmPassword, "Mật khẩu xác nhận không khớp", binding.edtConfirmPassword);
            return;
        }

        RegisterRequest request = new RegisterRequest(email, password, fullName,
                TextUtils.isEmpty(phone) ? null : phone, selectedRole, unitSelection.selected().getKey());
        String currentSignature = signature(request);

        long now = System.currentTimeMillis();
        if (AuthUiHelper.shouldReuseActiveOtpCooldownForSignature(
                currentSignature, lastRegistrationSignature, now, lastOtpSentTimestampMs, AuthUiHelper.OTP_COOLDOWN_MS)) {
            long remainingSec = AuthUiHelper.getRemainingCooldownSeconds(now, lastOtpSentTimestampMs, AuthUiHelper.OTP_COOLDOWN_MS);
            navigateToVerifyOtp(request, remainingSec);
            return;
        }

        authViewModel.sendOtp(request);
    }

    private static String signature(RegisterRequest request) {
        return AuthUiHelper.buildRegistrationSignature(request.getEmail(), request.getFullName(), request.getPhone(),
                request.getPassword(), request.getRole(), request.getAcademicUnitKey());
    }

    private void navigateToVerifyOtp(RegisterRequest request, long remainingCooldownSeconds) {
        Intent intent = new Intent(RegisterActivity.this, VerifyOtpActivity.class);
        intent.putExtra(Constants.EXTRA_REGISTRATION, request);
        intent.putExtra(Constants.EXTRA_REMAINING_COOLDOWN, remainingCooldownSeconds);
        startActivity(intent);
    }

    private void setLoading(boolean isLoading) {
        binding.btnRegister.setEnabled(!isLoading && unitSelection.selected() != null);
        binding.btnBack.setEnabled(!isLoading);
        binding.btnChangeRole.setEnabled(!isLoading);
        binding.tvBtnRegisterLabel.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.ivBtnRegisterArrow.setVisibility(isLoading ? View.GONE : View.VISIBLE);
        binding.progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
    }
}
