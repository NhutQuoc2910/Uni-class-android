package com.ppquang06.uniclassapp.ui.lecturer.classes;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.AttendanceSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse;
import com.ppquang06.uniclassapp.databinding.FragmentLecturerClassStatisticsBinding;
import com.ppquang06.uniclassapp.databinding.ItemLecturerStatsScoreBucketBinding;
import com.ppquang06.uniclassapp.databinding.ItemLecturerStatsWarningBinding;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.utils.AttendanceSummaryFormatter;

import java.text.NumberFormat;
import java.util.Locale;

public class LecturerClassStatisticsFragment extends Fragment {
    private FragmentLecturerClassStatisticsBinding binding;
    private LecturerManagementViewModel viewModel;
    private ClassStatisticsResponse renderedSnapshot;
    private String classId = "";
    private String classCode = "";
    private String className = "";
    private String semester = "";

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLecturerClassStatisticsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(LecturerManagementViewModel.class);
        if (getArguments() != null) {
            classId = getArguments().getString("classId", "");
            classCode = getArguments().getString("classCode", "");
            className = getArguments().getString("className", "");
            semester = getArguments().getString("semester", "");
        }

        setupTopBar();
        renderHeader(null);
        ViewCompat.setAccessibilityHeading(binding.tvStatsAttendanceHeading, true);
        ViewCompat.setAccessibilityHeading(binding.tvStatsWarningHeading, true);
        ViewCompat.setAccessibilityHeading(binding.tvStatsScoresHeading, true);

        binding.swipeRefreshStats.setColorSchemeResources(R.color.color_primary);
        binding.swipeRefreshStats.setOnRefreshListener(this::loadStatistics);
        binding.btnRetryStats.setOnClickListener(v -> loadStatistics());
        viewModel.getStatisticsState().observe(getViewLifecycleOwner(), this::render);
        loadStatistics();
    }

    private void setupTopBar() {
        var topBar = binding.topAppBar;
        topBar.getRoot().getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
        topBar.getRoot().setMinimumHeight(Math.round(getResources().getDisplayMetrics().density * 60));
        topBar.tvTitle.setText(R.string.class_statistics_title);
        topBar.tvTitle.setMaxLines(2);
        topBar.tvRoleBadge.setVisibility(View.GONE);
        topBar.ivAvatar.setVisibility(View.GONE);
        topBar.flBrandLogo.setVisibility(View.GONE);
        topBar.ivBack.setVisibility(View.VISIBLE);
        int size = Math.round(getResources().getDisplayMetrics().density * 48);
        topBar.ivBack.getLayoutParams().width = size;
        topBar.ivBack.getLayoutParams().height = size;
        topBar.ivBack.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
    }

    private void loadStatistics() {
        if (TextUtils.isEmpty(classId)) {
            binding.swipeRefreshStats.setRefreshing(false);
            showMessage(getString(R.string.stats_missing_class), false, false);
        } else {
            viewModel.loadClassStatistics(classId);
        }
    }

    private void render(UiState<ClassStatisticsResponse> state) {
        if (binding == null || state == null || state.isIdle()) return;
        ClassStatisticsResponse data = state.getData();
        boolean hasSnapshot = data != null;
        binding.statsCards.setVisibility(hasSnapshot ? View.VISIBLE : View.GONE);
        binding.swipeRefreshStats.setRefreshing(state.isLoading() && hasSnapshot);
        if (hasSnapshot && data != renderedSnapshot) {
            bindData(data);
            renderedSnapshot = data;
        }

        if (state.isLoading() && !hasSnapshot) {
            showMessage(getString(R.string.stats_loading), true, false);
        } else if (state.isError()) {
            if (hasSnapshot) {
                String message = getString(R.string.stats_refresh_error);
                if (!TextUtils.isEmpty(state.getMessage())) {
                    message += "\n" + state.getMessage();
                }
                showMessage(message, false, true);
            } else {
                showMessage(TextUtils.isEmpty(state.getMessage())
                        ? getString(R.string.stats_load_error) : state.getMessage(), false, true);
            }
        } else if (state.isSuccess() && !hasSnapshot) {
            showMessage(getString(R.string.stats_no_data), false, false);
        } else {
            binding.cardStatsMessage.setVisibility(View.GONE);
        }
    }

    private void showMessage(String message, boolean loading, boolean retry) {
        binding.cardStatsMessage.setVisibility(View.VISIBLE);
        binding.tvStatsMessage.setText(message);
        binding.pbLoadingStats.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnRetryStats.setVisibility(retry ? View.VISIBLE : View.GONE);
    }

    private void renderHeader(@Nullable ClassStatisticsResponse data) {
        if (data != null) {
            if (!TextUtils.isEmpty(data.getClassName())) className = data.getClassName();
            if (!TextUtils.isEmpty(data.getClassCode())) classCode = data.getClassCode();
            if (!TextUtils.isEmpty(data.getSemester())) semester = data.getSemester();
        }
        binding.tvStatClassName.setText(className.isEmpty() ? getString(R.string.nav_classes) : className);
        binding.tvStatClassCodeSemester.setText(classCode.isEmpty() ? semester
                : semester.isEmpty() ? classCode : classCode + " · " + semester);
        binding.tvStatClassCodeSemester.setVisibility(classCode.isEmpty() && semester.isEmpty() ? View.GONE : View.VISIBLE);
        binding.tvStatClassStatus.setVisibility(data == null ? View.GONE : View.VISIBLE);
        if (data != null) {
            boolean archived = "ARCHIVED".equalsIgnoreCase(data.getStatus());
            binding.tvStatClassStatus.setText(archived ? R.string.status_archived_pill : R.string.status_active_pill);
            binding.tvStatClassStatus.setBackgroundResource(archived ? R.drawable.bg_pill_gray : R.drawable.bg_pill_green);
            binding.tvStatClassStatus.setTextColor(requireContext().getColor(archived ? R.color.uc_text_secondary : R.color.color_success));
        }
    }

    private void bindData(ClassStatisticsResponse data) {
        renderHeader(data);
        AttendanceSummaryResponse summary = data.getAttendanceSummary();
        bindOverview(data, summary);
        renderWarningStudents(data, summary);
        renderScoreDistribution(data);
    }

    private void bindOverview(ClassStatisticsResponse data, @Nullable AttendanceSummaryResponse summary) {
        binding.tvOverallAttendanceRate.setText(formatAttendanceRate(data));
        boolean knownCounts = summary != null && summary.getExpectedCount() != null && summary.getExpectedCount() > 0
                && summary.getPresentCount() != null;
        binding.tvAttendanceRatio.setText(knownCounts
                ? getString(R.string.stats_attendance_ratio, summary.getPresentCount(), summary.getExpectedCount())
                : getString(R.string.stats_attendance_unknown));
        binding.tvEnrolledSummary.setText(summary != null && summary.getCompletedLessonCount() != null
                ? getString(R.string.stats_lessons_and_enrollment, summary.getCompletedLessonCount(), data.getEnrolledCount())
                : getString(R.string.stats_enrolled_count, data.getEnrolledCount()));

        long planned = summary != null && summary.getPlannedLessonCount() != null
                ? summary.getPlannedLessonCount() : data.getPlannedSessions();
        long closed = summary != null && summary.getClosedSessionCount() != null
                ? summary.getClosedSessionCount() : data.getCompletedAttendanceSessions();
        binding.tvClosedSessionProgress.setText(planned > 0
                ? getString(R.string.stats_session_progress_value, closed, planned)
                : getString(R.string.stats_session_progress_no_plan, closed));
        binding.progressAttendanceOverview.setVisibility(planned > 0 ? View.VISIBLE : View.GONE);
        binding.progressAttendanceOverview.setProgress(sessionProgress(closed, planned));
    }

    private void renderWarningStudents(ClassStatisticsResponse data, @Nullable AttendanceSummaryResponse summary) {
        binding.layoutWarningStudentsList.removeAllViews();
        if (summary != null && data.getWarningStudents() != null) {
            for (ClassMemberItemResponse student : data.getWarningStudents()) {
                AttendanceSummaryResponse attendance = student.getAttendanceSummary();
                if (attendance != null && attendance.exceedsAbsenceThreshold()) addWarningRow(student, attendance);
            }
        }

        int warningCount = binding.layoutWarningStudentsList.getChildCount();
        binding.tvWarningAbsentCount.setVisibility(warningCount > 0 ? View.VISIBLE : View.GONE);
        binding.tvWarningAbsentCount.setText(getString(R.string.stats_warning_count, warningCount));
        int emptyMessage;
        if (summary == null || summary.getPlannedLessonCount() == null || summary.getPlannedLessonCount() <= 0) {
            emptyMessage = R.string.stats_warning_no_schedule;
        } else if (data.getEnrolledCount() <= 0) {
            emptyMessage = R.string.stats_warning_no_members;
        } else if (summary.getClosedSessionCount() == null || summary.getClosedSessionCount() <= 0) {
            emptyMessage = R.string.stats_warning_no_attendance;
        } else {
            emptyMessage = R.string.stats_warning_empty;
        }
        binding.tvNoWarningStudents.setVisibility(warningCount == 0 ? View.VISIBLE : View.GONE);
        binding.tvNoWarningStudents.setText(emptyMessage);
    }

    private void addWarningRow(ClassMemberItemResponse student, AttendanceSummaryResponse attendance) {
        var row = ItemLecturerStatsWarningBinding.inflate(getLayoutInflater(), binding.layoutWarningStudentsList, false);
        row.tvWarningStudentName.setText(TextUtils.isEmpty(student.getFullName())
                ? getString(R.string.role_badge_student) : student.getFullName());
        row.tvWarningStudentCode.setVisibility(TextUtils.isEmpty(student.getStudentCode()) ? View.GONE : View.VISIBLE);
        row.tvWarningStudentCode.setText(getString(R.string.stats_warning_student_code, student.getStudentCode()));
        row.tvWarningStudentAbsence.setText(getString(R.string.stats_warning_absence_ratio,
                attendance.getRecordedAbsentCount(), attendance.getPlannedExpectedCount(),
                AttendanceSummaryFormatter.formatRate(attendance.getAbsenceRate())));
        binding.layoutWarningStudentsList.addView(row.getRoot());
    }

    private void renderScoreDistribution(ClassStatisticsResponse data) {
        binding.layoutScoreDistribution.removeAllViews();
        boolean hasPublishedScores = data.getScoredCount() > 0;
        binding.tvStatsScoresEmpty.setVisibility(hasPublishedScores ? View.GONE : View.VISIBLE);
        binding.tvAverageScore.setVisibility(hasPublishedScores ? View.VISIBLE : View.GONE);
        binding.tvScoredCount.setVisibility(hasPublishedScores ? View.VISIBLE : View.GONE);
        if (!hasPublishedScores) return;

        NumberFormat number = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        number.setMaximumFractionDigits(1);
        binding.tvAverageScore.setText(getString(R.string.stats_average_value, number.format(data.getAverageScore())));
        binding.tvScoredCount.setText(getString(R.string.stats_score_count, data.getScoredCount()));
        if (data.getScoreDistribution() == null) return;

        for (var bucket : data.getScoreDistribution()) {
            if (bucket == null || TextUtils.isEmpty(bucket.getLabel())) continue;
            var row = ItemLecturerStatsScoreBucketBinding.inflate(getLayoutInflater(), binding.layoutScoreDistribution, false);
            row.tvScoreBucketLabel.setText(getString(R.string.stats_score_bucket_label, bucket.getLabel().replace('-', '–'),
                    bucket.getCount(), AttendanceSummaryFormatter.formatRate((double) bucket.getPercentage())));
            row.scoreBucketBar.setProgress(bucket.getPercentage());
            binding.layoutScoreDistribution.addView(row.getRoot());
        }
    }

    public static String formatAttendanceRate(ClassStatisticsResponse data) {
        AttendanceSummaryResponse summary = data.getAttendanceSummary();
        return AttendanceSummaryFormatter.formatRate(summary == null ? null : summary.getRate());
    }

    public static int sessionProgress(long closed, long planned) {
        return planned > 0 ? (int) Math.min(100, Math.round(closed * 100.0 / planned)) : 0;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        renderedSnapshot = null;
        binding = null;
    }
}
