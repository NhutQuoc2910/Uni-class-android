package com.ppquang06.uniclassapp.ui.student.classes;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.OpenCourseClassItem;
import com.ppquang06.uniclassapp.databinding.FragmentStudentOpenClassesBinding;
import com.ppquang06.uniclassapp.ui.common.UiState;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class StudentOpenClassesFragment extends Fragment {

    private FragmentStudentOpenClassesBinding binding;
    private StudentOpenClassesViewModel viewModel;
    private StudentOpenClassAdapter adapter;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentOpenClassesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(StudentOpenClassesViewModel.class);
        binding.topAppBar.tvTitle.setText(R.string.student_enrollment_title);
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.ivBack.setOnClickListener(v -> NavHostFragment.findNavController(this).navigateUp());

        adapter = new StudentOpenClassAdapter(this::onClassAction);
        binding.rvOpenClasses.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvOpenClasses.setAdapter(adapter);
        binding.swipeRefresh.setColorSchemeResources(R.color.color_primary);
        binding.swipeRefresh.setOnRefreshListener(viewModel::refresh);
        binding.emptyState.getRoot().setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        binding.emptyState.tvEmptyTitle.setText(R.string.student_enrollment_empty);
        binding.emptyState.tvEmptyMessage.setText(R.string.student_enrollment_empty_help);
        binding.bannerError.getRoot().setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        binding.bannerError.tvBannerTitle.setText(R.string.student_enrollment_load_error);
        binding.bannerError.btnBannerAction.setVisibility(View.VISIBLE);
        binding.bannerError.btnBannerAction.setText(R.string.action_retry);
        binding.bannerError.btnBannerAction.setOnClickListener(v -> viewModel.refresh());

        binding.etSearch.setText(viewModel.getQuery());
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                viewModel.setQuery(text.toString());
            }
            @Override public void afterTextChanged(Editable text) {}
        });

        viewModel.load();
        viewModel.getClassesState().observe(getViewLifecycleOwner(), this::renderCatalog);
        viewModel.getSemesterOptions().observe(getViewLifecycleOwner(), this::renderSemesterOptions);
        viewModel.getEnrollmentState().observe(getViewLifecycleOwner(), this::renderEnrollment);
    }

    private void renderCatalog(UiState<List<OpenCourseClassItem>> state) {
        List<OpenCourseClassItem> items = state.getData();
        adapter.submitList(items == null ? Collections.emptyList() : items);
        binding.swipeRefresh.setRefreshing(state.isLoading());
        binding.emptyState.getRoot().setVisibility(
                state.isSuccess() && (items == null || items.isEmpty()) ? View.VISIBLE : View.GONE);
        binding.bannerError.getRoot().setVisibility(state.isError() ? View.VISIBLE : View.GONE);
        binding.bannerError.tvBannerSubtitle.setText(state.getMessage());
        updateActions();
    }

    private void renderSemesterOptions(Map<String, String> options) {
        binding.semesterChips.removeAllViews();
        binding.semesterFilters.setVisibility(options.size() >= 2 ? View.VISIBLE : View.GONE);
        if (options.size() < 2) {
            return;
        }
        addSemesterChip(null, getString(R.string.student_enrollment_all_semesters));
        options.forEach(this::addSemesterChip);
    }

    private void addSemesterChip(@Nullable String id, String label) {
        Chip chip = new Chip(requireContext());
        chip.setId(View.generateViewId());
        chip.setText(label);
        chip.setCheckable(true);
        chip.setEnsureMinTouchTargetSize(true);
        binding.semesterChips.addView(chip);
        chip.setChecked(Objects.equals(id, viewModel.getSemesterId()));
        chip.setOnClickListener(v -> viewModel.selectSemester(id));
    }

    private void renderEnrollment(UiState<CourseClassItem> state) {
        updateActions();
        if (state.isSuccess()) {
            Toast.makeText(requireContext(), R.string.student_enrollment_success, Toast.LENGTH_SHORT).show();
            viewModel.consumeEnrollmentResult();
        } else if (state.isError()) {
            Toast.makeText(requireContext(), StudentEnrollmentMessages.errorMessage(
                    requireContext(), state, R.string.student_enrollment_error_register), Toast.LENGTH_LONG).show();
            viewModel.consumeEnrollmentResult();
        }
    }

    private void updateActions() {
        adapter.setActionsEnabled(viewModel.getClassesState().getValue().isSuccess()
                && !viewModel.getEnrollmentState().getValue().isLoading());
    }

    private void onClassAction(OpenCourseClassItem course) {
        if (!course.isEnrolled()) {
            viewModel.enroll(course.getId());
            return;
        }

        NavController nav = NavHostFragment.findNavController(this);
        if (nav.getCurrentDestination() == null
                || nav.getCurrentDestination().getId() != R.id.nav_student_open_classes) {
            return;
        }
        Bundle args = new Bundle();
        args.putString("classId", course.getId());
        args.putString("classCode", course.getCode());
        args.putString("className", course.getName());
        args.putString("semester", course.getSemester());
        nav.navigate(R.id.nav_student_class_detail, args);
    }

    @Override
    public void onDestroyView() {
        binding.rvOpenClasses.setAdapter(null);
        super.onDestroyView();
        binding = null;
    }
}
