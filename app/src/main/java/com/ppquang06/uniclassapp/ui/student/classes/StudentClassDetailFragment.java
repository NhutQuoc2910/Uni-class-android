package com.ppquang06.uniclassapp.ui.student.classes;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayoutMediator;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.notifications.NotificationNavigation;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.databinding.FragmentStudentClassDetailBinding;
import com.ppquang06.uniclassapp.ui.common.UiState;

public class StudentClassDetailFragment extends Fragment {

    private FragmentStudentClassDetailBinding binding;
    private ClassDetailViewModel viewModel;
    private AlertDialog leaveConfirmation;
    private boolean initializedTabs;
    private TabLayoutMediator tabMediator;

    private String classId = "";
    private String classCode = "";
    private String className = "";
    private String semester = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentClassDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        readArguments();
        setupTopAppBar();
        setupHeaderInitial();
        setupViewModel();
        setupViewPager();
        if (!initializedTabs && savedInstanceState == null && getArguments() != null
                && NotificationNavigation.MATERIAL.equals(getArguments().getString(NotificationNavigation.TARGET_TYPE))) {
            binding.viewPager.setCurrentItem(ClassDetailPagerAdapter.TAB_MATERIALS, false);
        }
        initializedTabs = true;
    }

    private void readArguments() {
        if (getArguments() != null) {
            classId = getArguments().getString("classId", "");
            classCode = getArguments().getString("classCode", "");
            className = getArguments().getString("className", "");
            semester = getArguments().getString("semester", "");
        }
    }

    private void setupTopAppBar() {
        binding.topAppBar.tvTitle.setText(R.string.class_detail_title);
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.ivBack.setOnClickListener(v -> {
            try {
                Navigation.findNavController(v).navigateUp();
            } catch (Exception ignored) {}
        });
    }

    private void setupHeaderInitial() {
        if (className != null && !className.isEmpty()) {
            binding.tvClassName.setText(className);
        } else {
            binding.tvClassName.setText(R.string.class_detail_title);
        }

        StringBuilder meta = new StringBuilder();
        if (classCode != null && !classCode.isEmpty()) {
            meta.append(classCode);
        }
        if (semester != null && !semester.isEmpty()) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(semester);
        }
        binding.tvClassMeta.setText(meta.toString());

        binding.btnLeaveClass.setOnClickListener(v -> confirmLeave());
        binding.btnViewGrades.setOnClickListener(v -> {
            Bundle bundle = new Bundle();
            String cid = classId;
            String ccode = classCode;
            String cname = className;
            if (viewModel != null && viewModel.getClassDetail().getValue() != null) {
                ClassDetailResponse d = viewModel.getClassDetail().getValue();
                if (d.getId() != null && !d.getId().isEmpty()) cid = d.getId();
                if (d.getCode() != null && !d.getCode().isEmpty()) ccode = d.getCode();
                if (d.getName() != null && !d.getName().isEmpty()) cname = d.getName();
            }
            bundle.putString("classId", cid);
            bundle.putString("classCode", ccode);
            bundle.putString("className", cname);
            try {
                Navigation.findNavController(v).navigate(R.id.nav_student_grades, bundle);
            } catch (Exception ignored) {}
        });
    }

    private void setupViewPager() {
        ClassDetailPagerAdapter pagerAdapter = new ClassDetailPagerAdapter(this);
        binding.viewPager.setAdapter(pagerAdapter);

        tabMediator = new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> {
            switch (position) {
                case ClassDetailPagerAdapter.TAB_ANNOUNCEMENTS:
                    tab.setText(R.string.tab_announcements);
                    break;
                case ClassDetailPagerAdapter.TAB_MATERIALS:
                    tab.setText(R.string.tab_materials);
                    break;
                case ClassDetailPagerAdapter.TAB_ASSIGNMENTS:
                    tab.setText(R.string.tab_assignments);
                    break;
                case ClassDetailPagerAdapter.TAB_ATTENDANCE:
                    tab.setText(R.string.tab_attendance);
                    break;
            }
        });
        tabMediator.attach();
    }

    private void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(ClassDetailViewModel.class);

        viewModel.getClassDetail().observe(getViewLifecycleOwner(), this::bindHeader);

        viewModel.getIsLoading().observe(getViewLifecycleOwner(), loading -> {
            if (binding != null && loading != null) {
                binding.pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.getClassDetailState().observe(getViewLifecycleOwner(), state -> {
            renderLeaveAction();
            if (state == null || !state.isError() || binding == null) return;
            if (state.isAccessUnavailable()) {
                binding.viewPager.setVisibility(View.GONE);
                binding.btnViewGrades.setEnabled(false);
                Toast.makeText(requireContext(), R.string.class_access_unavailable, Toast.LENGTH_SHORT).show();
                returnToClassList();
            } else if (state.getMessage() != null) {
                Toast.makeText(requireContext(), state.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getLeaveClassState().observe(getViewLifecycleOwner(), this::renderLeaveResult);
        if (!viewModel.getLeaveClassState().getValue().isSuccess()) {
            reload();
        }
    }

    private void confirmLeave() {
        if (!viewModel.canLeave() || leaveConfirmation != null) {
            return;
        }
        leaveConfirmation = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.student_enrollment_leave)
                .setMessage(R.string.student_enrollment_confirm_leave)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.student_enrollment_leave, (dialog, which) -> viewModel.leaveClass())
                .create();
        leaveConfirmation.setOnDismissListener(dialog -> leaveConfirmation = null);
        leaveConfirmation.show();
    }

    private void renderLeaveAction() {
        boolean leaving = viewModel.getLeaveClassState().getValue().isLoading();
        boolean canLeave = viewModel.canLeave();
        binding.btnLeaveClass.setVisibility(canLeave || leaving ? View.VISIBLE : View.GONE);
        binding.btnLeaveClass.setEnabled(canLeave);
        binding.btnLeaveClass.setText(leaving ? R.string.student_enrollment_leaving : R.string.student_enrollment_leave);
        if (!canLeave && leaveConfirmation != null) {
            leaveConfirmation.dismiss();
        }
    }

    private void renderLeaveResult(UiState<Void> state) {
        renderLeaveAction();
        if (state.isSuccess()) {
            Toast.makeText(requireContext(), R.string.student_enrollment_leave_success, Toast.LENGTH_SHORT).show();
            viewModel.consumeLeaveClassResult();
            returnToClassList();
        } else if (state.isError()) {
            Toast.makeText(requireContext(), StudentEnrollmentMessages.errorMessage(
                    requireContext(), state, R.string.student_enrollment_error_leave), Toast.LENGTH_LONG).show();
            viewModel.consumeLeaveClassResult();
        }
    }

    private void returnToClassList() {
        NavController nav = Navigation.findNavController(binding.getRoot());
        if (!nav.popBackStack(R.id.nav_student_classes, false)) {
            nav.navigate(R.id.nav_student_classes, null, new NavOptions.Builder()
                    .setPopUpTo(R.id.nav_student_class_detail, true)
                    .build());
        }
    }

    private void bindHeader(@Nullable ClassDetailResponse detail) {
        if (detail == null || binding == null) return;

        if (detail.getName() != null && !detail.getName().isEmpty()) {
            binding.tvClassName.setText(detail.getName());
        }

        StringBuilder meta = new StringBuilder();
        if (detail.getCode() != null && !detail.getCode().isEmpty()) {
            meta.append(detail.getCode());
        }
        if (detail.getRoom() != null && !detail.getRoom().isEmpty()) {
            if (meta.length() > 0) meta.append(" · ");
            String room = detail.getRoom().trim();
            if (!room.startsWith("Phòng")) {
                room = "Phòng " + room;
            }
            meta.append(room);
        }
        if (detail.getLecturerName() != null && !detail.getLecturerName().isEmpty()) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(detail.getLecturerName());
        }
        if (meta.length() == 0 && detail.getSemester() != null && !detail.getSemester().isEmpty()) {
            meta.append(detail.getSemester());
        }

        binding.tvClassMeta.setText(meta.toString());
    }

    public void reload() {
        if (viewModel != null && getContext() != null) {
            viewModel.loadClassDetail(requireContext(), classId, classCode, className, semester);
        }
    }

    @Override
    public void onDestroyView() {
        tabMediator.detach();
        tabMediator = null;
        if (leaveConfirmation != null) {
            leaveConfirmation.dismiss();
        }
        super.onDestroyView();
        binding = null;
    }
}
