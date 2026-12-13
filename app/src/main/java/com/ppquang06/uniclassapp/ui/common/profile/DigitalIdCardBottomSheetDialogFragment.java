package com.ppquang06.uniclassapp.ui.common.profile;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.databinding.DialogDigitalIdCardBottomSheetBinding;
import com.ppquang06.uniclassapp.ui.common.BaseBottomSheetDialogFragment;
import com.ppquang06.uniclassapp.utils.AcademicProfileHelper;
import com.ppquang06.uniclassapp.utils.SessionManager;
import com.ppquang06.uniclassapp.utils.UriFileMultipartHelper;

public class DigitalIdCardBottomSheetDialogFragment extends BaseBottomSheetDialogFragment {

    private static final String ARG_IS_LECTURER = "isLecturer";

    private DialogDigitalIdCardBottomSheetBinding binding;
    private boolean isLecturer = false;

    public static DigitalIdCardBottomSheetDialogFragment newInstance(boolean isLecturer) {
        DigitalIdCardBottomSheetDialogFragment fragment = new DigitalIdCardBottomSheetDialogFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IS_LECTURER, isLecturer);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            isLecturer = getArguments().getBoolean(ARG_IS_LECTURER, false);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = DialogDigitalIdCardBottomSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bindData();
        binding.ivClose.setOnClickListener(v -> dismiss());
    }

    private void bindData() {
        if (binding == null || getContext() == null) return;

        UserResponse user = SessionManager.getInstance(requireContext()).getUser();
        if (user == null) {
            dismiss();
            return;
        }

        // Header and Title
        if (isLecturer) {
            binding.tvSheetTitle.setText(R.string.profile_lecturer_card_title);
            binding.ivHeaderIcon.setImageResource(R.drawable.ic_shield_check);
            binding.tvCardRoleBadge.setText(R.string.role_badge_lecturer);
        } else {
            binding.tvSheetTitle.setText(R.string.profile_student_card_title);
            binding.ivHeaderIcon.setImageResource(R.drawable.ic_graduation_cap);
            binding.tvCardRoleBadge.setText(R.string.role_badge_student);
        }

        // Full Name
        String fullName = !TextUtils.isEmpty(user.getFullName())
                ? user.getFullName()
                : getString(isLecturer ? R.string.role_badge_lecturer : R.string.role_badge_student);
        binding.tvCardFullName.setText(fullName);

        // ID Number
        String idNumber = isLecturer
                ? AcademicProfileHelper.resolveLecturerId(user)
                : AcademicProfileHelper.resolveStudentId(user);
        AcademicCodeBadge.bind(binding.tvCardIdNumber,
                isLecturer ? R.string.profile_lecturer_code : R.string.profile_student_code, idNumber);

        // Avatar
        String initial = !TextUtils.isEmpty(fullName) ? fullName.trim().substring(0, 1).toUpperCase() : (isLecturer ? "G" : "S");
        binding.tvCardAvatarInitial.setText(initial);
        if (!TextUtils.isEmpty(user.getAvatarUrl())) {
            String resolvedAvatar = UriFileMultipartHelper.resolveFullFileUrl(user.getAvatarUrl());
            binding.ivCardAvatar.setVisibility(View.VISIBLE);
            binding.tvCardAvatarInitial.setVisibility(View.GONE);
            Glide.with(this)
                    .load(resolvedAvatar)
                    .circleCrop()
                    .placeholder(R.drawable.bg_circle_aura)
                    .error(R.drawable.bg_circle_aura)
                    .into(binding.ivCardAvatar);
        } else {
            binding.ivCardAvatar.setVisibility(View.GONE);
            binding.tvCardAvatarInitial.setVisibility(View.VISIBLE);
        }

        binding.tvLabelField1.setText(isLecturer ? R.string.profile_issuing_unit : R.string.profile_major);
        binding.tvCardField1.setText(AcademicProfileHelper.resolveAcademicUnit(user));
        binding.tvLabelField2.setText(isLecturer ? R.string.profile_current_unit : R.string.profile_faculty);
        binding.tvCardField2.setText(AcademicProfileHelper.resolveFaculty(user));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
