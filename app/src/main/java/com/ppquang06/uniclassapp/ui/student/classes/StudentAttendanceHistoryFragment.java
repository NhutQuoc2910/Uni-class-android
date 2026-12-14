package com.ppquang06.uniclassapp.ui.student.classes;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.AttendanceSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.databinding.FragmentStudentAttendanceHistoryBinding;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.common.adapter.AttendanceRecordAdapter;
import com.ppquang06.uniclassapp.utils.AttendanceSummaryFormatter;

import java.util.Collections;
import java.util.List;

public class StudentAttendanceHistoryFragment extends Fragment {

    private FragmentStudentAttendanceHistoryBinding binding;
    private AttendanceRecordAdapter adapter;
    private ClassDetailViewModel viewModel;

    private String classId = "";
    private String classCode = "";
    private String className = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentAttendanceHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(ClassDetailViewModel.class);

        readArguments();
        setupTopAppBar();
        setupRecyclerView();
        setupListeners();
        observeViewModel();
        loadAttendanceData();
    }

    private void readArguments() {
        if (getArguments() != null) {
            classId = getArguments().getString("classId", "");
            classCode = getArguments().getString("classCode", "");
            className = getArguments().getString("className", "");
        }
    }

    private void setupTopAppBar() {
        binding.topAppBar.tvTitle.setText("Lịch sử điểm danh");
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.ivBack.setOnClickListener(v -> {
            try {
                Navigation.findNavController(v).navigateUp();
            } catch (Exception ignored) {}
        });
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
    }

    private void setupRecyclerView() {
        adapter = new AttendanceRecordAdapter();
        binding.rvAttendanceRecords.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAttendanceRecords.setAdapter(adapter);
    }

    private void setupListeners() {
        binding.swipeRefresh.setColorSchemeResources(R.color.color_primary);
        binding.swipeRefresh.setOnRefreshListener(this::loadAttendanceData);
    }

    private void observeViewModel() {
        viewModel.getClassDetailState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    binding.swipeRefresh.setRefreshing(true);
                    if (state.getData() != null) {
                        bindData(state.getData());
                    }
                    break;
                case SUCCESS:
                    binding.swipeRefresh.setRefreshing(false);
                    if (state.getData() != null) {
                        bindData(state.getData());
                    }
                    break;
                case ERROR:
                    binding.swipeRefresh.setRefreshing(false);
                    if (state.getData() != null) {
                        bindData(state.getData());
                    } else {
                        String msg = state.getMessage() != null ? state.getMessage() : "Không thể tải lịch sử điểm danh";
                        if (getContext() != null) {
                            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                        }
                    }
                    break;
                case IDLE:
                    break;
            }
        });
    }

    private void loadAttendanceData() {
        if (getContext() == null) return;

        if (classId == null || classId.trim().isEmpty()) {
            binding.swipeRefresh.setRefreshing(false);
            Toast.makeText(requireContext(), "Mã lớp học không hợp lệ", Toast.LENGTH_SHORT).show();
            ClassDetailResponse empty = new ClassDetailResponse();
            empty.setId("");
            empty.setCode(classCode);
            empty.setName(className);
            empty.setAttendanceRecords(Collections.emptyList());
            bindData(empty);
            return;
        }

        viewModel.loadClassDetail(classId, classCode, className, null);
    }

    private void bindData(@NonNull ClassDetailResponse detail) {
        if (binding == null || getContext() == null) return;

        // Class Name
        String displayName = detail.getName();
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = (className != null && !className.trim().isEmpty()) ? className : "Lớp học";
        }
        binding.tvClassName.setText(displayName);

        AttendanceSummaryResponse summary = detail.getAttendanceSummary();
        Long present = summary == null ? null : summary.getPresentCount();
        Long expected = summary == null ? null : summary.getExpectedCount();
        Long completed = summary == null ? null : summary.getCompletedLessonCount();
        Long planned = summary == null ? null : summary.getPlannedLessonCount();
        Long absent = summary == null ? null : summary.getRecordedAbsentCount();
        Long plannedExpected = summary == null ? null : summary.getPlannedExpectedCount();
        Double rate = summary == null ? null : summary.getRate();
        Double absenceRate = summary == null ? null : summary.getAbsenceRate();

        binding.tvCourseProgress.setText(getString(R.string.attendance_summary_course_progress,
                AttendanceSummaryFormatter.formatFraction(completed, planned)));
        binding.tvAttendanceRate.setText(getString(R.string.attendance_summary_rate_label,
                AttendanceSummaryFormatter.formatRate(rate)));
        binding.tvPresentCount.setText(AttendanceSummaryFormatter.formatFraction(present, expected));
        binding.tvAbsentCount.setText(AttendanceSummaryFormatter.formatCount(absent));
        binding.tvRemainingCount.setText(AttendanceSummaryFormatter.formatCount(remainingLessons(summary)));

        binding.tvAbsentRatio.setText(absenceRate == null ? AttendanceSummaryFormatter.formatRate(null)
                : getString(R.string.attendance_summary_absence_ratio,
                        AttendanceSummaryFormatter.formatFraction(absent, plannedExpected),
                        AttendanceSummaryFormatter.formatRate(absenceRate)));
        binding.pbAbsentProgress.setProgress(absenceRate == null ? 0 : (int) Math.round(absenceRate));
        binding.pbAbsentProgress.setVisibility(absenceRate == null ? View.GONE : View.VISIBLE);

        boolean showWarning = summary != null && summary.exceedsAbsenceThreshold();
        if (showWarning) {
            binding.bannerWarning.getRoot().setVisibility(View.VISIBLE);
            binding.bannerWarning.tvBannerTitle.setText(R.string.attendance_summary_warning_title);
            binding.bannerWarning.tvBannerTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_error));
            binding.bannerWarning.tvBannerSubtitle.setText(getString(R.string.attendance_summary_warning_body,
                    AttendanceSummaryFormatter.formatRate(absenceRate)));
            binding.bannerWarning.tvBannerSubtitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            binding.bannerWarning.ivBannerIcon.setImageResource(R.drawable.ic_error_circle);
            binding.bannerWarning.ivBannerIcon.setColorFilter(ContextCompat.getColor(requireContext(), R.color.color_error));
            binding.bannerWarning.btnBannerAction.setVisibility(View.GONE);

            ViewCompat.setBackgroundTintList(
                    binding.bannerWarning.cardBanner,
                    ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.color_error_container))
            );

            binding.tvAbsentCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_error));
            binding.tvAbsentRatio.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_error));
            binding.pbAbsentProgress.setProgressTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.color_error)));
        } else {
            binding.bannerWarning.getRoot().setVisibility(View.GONE);
            binding.tvAbsentCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
            binding.tvAbsentRatio.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
            binding.pbAbsentProgress.setProgressTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.color_absence)));
        }

        List<ClassDetailResponse.AttendanceSessionRecordItem> records = detail.getAttendanceRecords();
        adapter.submitList(records != null ? records : Collections.emptyList());
        boolean isEmpty = (records == null || records.isEmpty());
        binding.rvAttendanceRecords.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        binding.tvEmptyAttendance.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
    }

    static Long remainingLessons(AttendanceSummaryResponse summary) {
        if (summary == null || summary.getPlannedLessonCount() == null || summary.getCompletedLessonCount() == null) {
            return null;
        }
        return Math.max(0, summary.getPlannedLessonCount() - summary.getCompletedLessonCount());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
