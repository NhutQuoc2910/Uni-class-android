package com.ppquang06.uniclassapp.ui.lecturer.assignments;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.request.GradeSubmissionRequest;
import com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse;
import com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse.SubmissionItem;
import com.ppquang06.uniclassapp.databinding.DialogPublishGradeBinding;
import com.ppquang06.uniclassapp.databinding.FragmentLecturerGradingBinding;
import com.ppquang06.uniclassapp.ui.common.UiBadgeHelper;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.utils.StoredFileDownloader;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LecturerGradingFragment extends Fragment {

    private FragmentLecturerGradingBinding binding;
    private GradingViewModel viewModel;
    private final Gson gson = new Gson();

    private String assignmentId = "";
    private String assignmentTitle = "";
    private String studentId = "";
    private String studentName = "";

    private List<SubmissionItem> submissions = new ArrayList<>();
    private int currentIndex = 0;
    private String renderedScore = "";
    private String renderedFeedback = "";
    private boolean draftActionsSupported;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLecturerGradingBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(GradingViewModel.class);

        String lastStudent = submissions.isEmpty() ? null : submissions.get(currentIndex).getStudentId();
        submissions.clear();
        parseArguments();
        if (submissions.isEmpty()) {
            Toast.makeText(requireContext(), "Không có bài nộp nào để chấm", Toast.LENGTH_SHORT).show();
            NavHostFragment.findNavController(this).popBackStack();
            return;
        }

        String restoredStudent = savedInstanceState == null ? lastStudent : savedInstanceState.getString("gradingStudent");
        currentIndex = indexOfStudent(submissions, restoredStudent, currentIndex);
        setupTopBar();
        setupQuickScoreChips();
        setupStudentSwitcher();
        setupActionButtons();
        displayStudent(currentIndex);
        setGradeActionsEnabled(false);
        observeViewModel();
        UiState<AssignmentSubmissionListResponse> write = viewModel.getGradeState().getValue();
        if (write == null || !write.isLoading()) viewModel.loadSubmissions(assignmentId);
    }

    private void parseArguments() {
        if (getArguments() == null) return;

        assignmentId = getArguments().getString("assignmentId", "");
        assignmentTitle = getArguments().getString("assignmentTitle", "");
        studentId = getArguments().getString("studentId", "");
        studentName = getArguments().getString("studentName", "");
        int initialIndex = getArguments().getInt("initialIndex", 0);

        String json = getArguments().getString("submissionsJson", "");
        if (!TextUtils.isEmpty(json)) {
            try {
                Type listType = new TypeToken<List<SubmissionItem>>() {}.getType();
                List<SubmissionItem> parsed = gson.fromJson(json, listType);
                if (parsed != null && !parsed.isEmpty()) {
                    submissions.addAll(parsed);
                }
            } catch (Exception ignored) {}
        }

        // Clamp index
        if (!submissions.isEmpty()) {
            if (initialIndex >= 0 && initialIndex < submissions.size()) {
                currentIndex = initialIndex;
            } else {
                currentIndex = 0;
                // Try matching studentId
                for (int i = 0; i < submissions.size(); i++) {
                    if (submissions.get(i).getStudentId().equals(studentId)) {
                        currentIndex = i;
                        break;
                    }
                }
            }
        }
    }

    private void setupTopBar() {
        binding.topAppBar.tvTitle.setText(R.string.grading_title);
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.ivBack.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
    }

    private void setupQuickScoreChips() {
        binding.chipScore10.setOnClickListener(v -> setScoreInputValue(10.0));
        binding.chipScore9.setOnClickListener(v -> setScoreInputValue(9.0));
        binding.chipScore85.setOnClickListener(v -> setScoreInputValue(8.5));
        binding.chipScore8.setOnClickListener(v -> setScoreInputValue(8.0));
        binding.chipScore7.setOnClickListener(v -> setScoreInputValue(7.0));
        binding.chipScore5.setOnClickListener(v -> setScoreInputValue(5.0));
    }

    private void setScoreInputValue(double score) {
        String scoreStr = (score == Math.floor(score)) ?
                String.format(Locale.US, "%.0f", score) :
                String.format(Locale.US, "%.1f", score);
        binding.etScore.setText(scoreStr);
        binding.tilScore.setError(null);
    }

    private void setupStudentSwitcher() {
        int actionHeight = (int) (56 * getResources().getDisplayMetrics().density
                * Math.max(1f, getResources().getConfiguration().fontScale) + 0.5f);
        binding.btnSaveDraft.getLayoutParams().height = actionHeight;
        binding.btnPublishGrade.getLayoutParams().height = actionHeight;
        binding.btnPrevStudent.setOnClickListener(v -> {
            if (currentIndex > 0) {
                rememberInputs(false);
                currentIndex--;
                displayStudent(currentIndex);
            }
        });

        binding.btnNextStudent.setOnClickListener(v -> {
            if (currentIndex < submissions.size() - 1) {
                rememberInputs(false);
                currentIndex++;
                displayStudent(currentIndex);
            }
        });
    }

    private void setGradeActionsEnabled(boolean enabled) {
        binding.btnSaveDraft.setEnabled(enabled && draftActionsSupported);
        binding.btnPublishGrade.setEnabled(enabled && draftActionsSupported);
        binding.btnPrevStudent.setEnabled(enabled && currentIndex > 0);
        binding.btnNextStudent.setEnabled(enabled && currentIndex < submissions.size() - 1);
        binding.etScore.setEnabled(enabled);
        binding.etFeedback.setEnabled(enabled);
    }

    private void setupActionButtons() {
        binding.btnOpenFile.setOnClickListener(v -> openSubmittedFile());
        binding.btnSaveDraft.setOnClickListener(v -> saveDraftGrade());
        binding.btnPublishGrade.setOnClickListener(v -> showPublishGradeDialog());
        binding.btnRetryGradeData.setOnClickListener(v -> {
            rememberInputs(false);
            viewModel.loadSubmissions(assignmentId);
        });
    }

    private void showReviewMessage(int message, boolean retry) {
        binding.tvGradeReviewStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) binding.tvGradeReviewStatus.setText(message);
        binding.btnRetryGradeData.setVisibility(retry ? View.VISIBLE : View.GONE);
    }

    private void observeViewModel() {
        viewModel.getSubmissionsState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null || state.isIdle()) return;
            binding.pbLoading.setVisibility(state.isLoading() ? View.VISIBLE : View.GONE);
            if (state.isLoading()) {
                setGradeActionsEnabled(false);
                return;
            }
            if (!state.isSuccess() || state.getData() == null || state.getData().getSubmissions() == null) {
                draftActionsSupported = false;
                showReviewMessage(R.string.grading_review_load_failed, true);
            } else {
                applySubmissions(state.getData());
                if (submissions.isEmpty()) showReviewMessage(R.string.grading_no_students, false);
                else if (!draftActionsSupported) showReviewMessage(R.string.grading_drafts_unavailable, true);
                else if (viewModel.refreshAfterGradeError) showReviewMessage(R.string.grading_review_updated, false);
                else showReviewMessage(0, false);
            }
            var write = viewModel.getGradeState().getValue();
            setGradeActionsEnabled(write == null || !write.isLoading());
        });
        viewModel.getGradeState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null || state.isIdle()) return;
            binding.pbLoading.setVisibility(state.isLoading() ? View.VISIBLE : View.GONE);
            if (state.isLoading()) {
                setGradeActionsEnabled(false);
                return;
            }
            viewModel.resetGradeState();
            if (state.isError()) {
                viewModel.refreshAfterGradeError = true;
                setGradeActionsEnabled(false);
                showReviewMessage(R.string.grading_review_refreshing, false);
                if (state.getMessage() != null) {
                    Toast.makeText(requireContext(), state.getMessage(), Toast.LENGTH_SHORT).show();
                }
                viewModel.loadSubmissions(assignmentId);
                return;
            }
            viewModel.edits.clear(assignmentId, viewModel.gradingStudentId);
            viewModel.refreshAfterGradeError = false;
            showReviewMessage(0, false);
            if (state.getData() != null && state.getData().getSubmissions() != null) {
                applySubmissions(state.getData());
                setGradeActionsEnabled(true);
            } else {
                setGradeActionsEnabled(false);
                viewModel.loadSubmissions(assignmentId);
            }
            if (viewModel.publishesGrade) onGradePublishedSuccess();
            else Toast.makeText(requireContext(), R.string.toast_draft_saved, Toast.LENGTH_SHORT).show();
        });
    }

    private void applySubmissions(AssignmentSubmissionListResponse data) {
        String selected = submissions.isEmpty() ? studentId : submissions.get(currentIndex).getStudentId();
        submissions = new ArrayList<>(data.getSubmissions());
        currentIndex = indexOfStudent(submissions, selected, 0);
        draftActionsSupported = data.isDraftActionsSupported() && !submissions.isEmpty();
        if (!submissions.isEmpty()) displayStudent(currentIndex);
    }

    private static int indexOfStudent(List<SubmissionItem> items, String studentId, int fallback) {
        for (int index = 0; index < items.size(); index++) {
            if (java.util.Objects.equals(items.get(index).getStudentId(), studentId)) return index;
        }
        return fallback;
    }

    private void rememberInputs(boolean submitting) {
        if (binding == null || submissions.isEmpty()) return;
        String score = binding.etScore.getText().toString();
        String feedback = binding.etFeedback.getText().toString();
        if (submitting || !score.equals(renderedScore) || !feedback.equals(renderedFeedback)) {
            viewModel.edits.put(assignmentId, submissions.get(currentIndex).getStudentId(), score, feedback);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        rememberInputs(false);
        if (!submissions.isEmpty()) {
            outState.putString("gradingStudent", submissions.get(currentIndex).getStudentId());
        }
        super.onSaveInstanceState(outState);
    }

    private void displayStudent(int index) {
        if (index < 0 || index >= submissions.size() || binding == null) return;

        SubmissionItem item = submissions.get(index);

        // Avatar Initial
        String initial = item.getAvatarInitial();
        if (TextUtils.isEmpty(initial)) {
            initial = getInitialFromName(item.getStudentName());
        }
        binding.tvAvatarInitial.setText(initial);

        // Student Info
        binding.tvStudentName.setText(item.getStudentName() != null ? item.getStudentName() : "");
        String code = item.getStudentCode() != null ? "MSSV: " + item.getStudentCode() : "";
        binding.tvStudentCode.setText(code);
        if (binding.tvStudentPositionIndicator != null && !submissions.isEmpty()) {
            binding.tvStudentPositionIndicator.setText(String.format(Locale.getDefault(), "%d / %d", (index + 1), submissions.size()));
        }

        // File details
        if (StoredFileDownloader.hasFile(item.getFileUrl())) {
            binding.layoutFileDetails.setVisibility(View.VISIBLE);
            binding.tvNoFileWarning.setVisibility(View.GONE);
            binding.tvFileName.setText((item.getFileName() != null ? item.getFileName() : extractFileName(item.getFileUrl())));
            binding.btnOpenFile.setEnabled(true);

            if (item.isSubmitted()) {
                String submittedAt = UiBadgeHelper.formatIsoDateShort(item.getSubmittedAt());
                binding.tvSubmissionDate.setText(submittedAt.isEmpty() ? getString(R.string.status_submitted)
                        : getString(R.string.assignment_submission_time_prefix, submittedAt));
                if (item.isLate()) {
                    binding.tvFileStatusBadge.setText(R.string.status_late);
                    binding.tvFileStatusBadge.setBackgroundResource(R.drawable.bg_pill_warning);
                    binding.tvFileStatusBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_warning));
                } else {
                    binding.tvFileStatusBadge.setText(R.string.status_on_time);
                    binding.tvFileStatusBadge.setBackgroundResource(R.drawable.bg_pill_green);
                    binding.tvFileStatusBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.color_success));
                }
            } else {
                binding.tvSubmissionDate.setText("Chưa nộp");
                binding.tvFileStatusBadge.setText(R.string.status_not_submitted);
                binding.tvFileStatusBadge.setBackgroundResource(R.drawable.bg_pill_gray);
                binding.tvFileStatusBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }
        } else {
            binding.layoutFileDetails.setVisibility(View.GONE);
            binding.tvNoFileWarning.setVisibility(View.VISIBLE);
            binding.btnOpenFile.setEnabled(false);
        }

        // Score
        binding.tilScore.setError(null);
        Double editableScore = item.getDraftScore() != null ? item.getDraftScore() : item.getScore();
        if (editableScore != null) {
            String scoreStr = (editableScore == Math.floor(editableScore)) ?
                    String.format(Locale.US, "%.0f", editableScore) :
                    String.format(Locale.US, "%.1f", editableScore);
            binding.etScore.setText(scoreStr);
        } else {
            binding.etScore.setText("");
        }

        // Feedback
        String editableFeedback = item.getDraftScore() != null ? item.getDraftFeedback() : item.getFeedback();
        if (!TextUtils.isEmpty(editableFeedback)) {
            binding.etFeedback.setText(editableFeedback);
        } else {
            binding.etFeedback.setText("");
        }

        GradingEdits.Edit kept = viewModel.edits.get(assignmentId, item.getStudentId());
        if (kept != null) {
            binding.etScore.setText(kept.score);
            binding.etFeedback.setText(kept.feedback);
        }
        renderedScore = binding.etScore.getText().toString();
        renderedFeedback = binding.etFeedback.getText().toString();

        // Navigation buttons state
        binding.btnPrevStudent.setEnabled(index > 0);
        binding.btnNextStudent.setEnabled(index < submissions.size() - 1);

        updateGradingProgress();
    }

    private void updateGradingProgress() {
        int gradedCount = 0;
        int total = submissions.size();
        for (SubmissionItem item : submissions) {
            if (item.getScore() != null) {
                gradedCount++;
            }
        }

        binding.tvGradingProgress.setText(getString(R.string.label_grading_progress, gradedCount, total));
        int percent = (total > 0) ? (gradedCount * 100) / total : 0;
        binding.progressGraded.setProgress(percent);
        binding.tvGradingPercent.setText(percent + "%");
    }


    private Double validateAndGetScore() {
        binding.tilScore.setError(null);
        String scoreStr = binding.etScore.getText() != null ? binding.etScore.getText().toString().trim() : "";
        if (TextUtils.isEmpty(scoreStr)) {
            binding.tilScore.setError(getString(R.string.err_invalid_score));
            return null;
        }

        Double score = com.ppquang06.uniclassapp.utils.GradeScoreParser.parse(scoreStr);
        if (score == null) binding.tilScore.setError(getString(R.string.err_invalid_score));
        return score;
    }

    private void openSubmittedFile() {
        if (currentIndex < 0 || currentIndex >= submissions.size()) return;
        SubmissionItem item = submissions.get(currentIndex);
        StoredFileDownloader.open(this, item.getFileUrl(), null);
    }

    private void saveDraftGrade() {
        if (!draftActionsSupported || submissions.isEmpty()) return;
        Double score = validateAndGetScore();
        if (score == null) return;

        SubmissionItem item = submissions.get(currentIndex);
        String feedback = binding.etFeedback.getText() != null ? binding.etFeedback.getText().toString().trim() : "";

        GradeSubmissionRequest request = new GradeSubmissionRequest(score, feedback, false, "SAVE_DRAFT")
                .withReviewVersions(item.getSubmissionVersion(), item.getDraftVersion(), null);
        rememberInputs(true);
        viewModel.gradeSubmission(assignmentId, item.getStudentId(), request);
    }

    private void showPublishGradeDialog() {
        if (!draftActionsSupported || submissions.isEmpty()) return;
        Double score = validateAndGetScore();
        if (score == null) return;

        SubmissionItem reviewedItem = submissions.get(currentIndex);
        String reviewedFeedback = binding.etFeedback.getText() != null ? binding.etFeedback.getText().toString().trim() : "";
        DialogPublishGradeBinding dialogBinding = DialogPublishGradeBinding.inflate(getLayoutInflater());

        new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogBinding.getRoot())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.btn_confirm_publish, (dialog, which) -> {
                    boolean publishAll = dialogBinding.rbPublishAll.isChecked();
                    confirmPublishGrade(score, publishAll, reviewedItem, reviewedFeedback);
                })
                .show();
    }

    private void confirmPublishGrade(double score, boolean publishAll, SubmissionItem item, String feedback) {
        if (!draftActionsSupported || submissions.isEmpty() || binding == null || !binding.btnPublishGrade.isEnabled()) return;
        if (!java.util.Objects.equals(item.getStudentId(), submissions.get(currentIndex).getStudentId())) return;

        GradeSubmissionRequest request = new GradeSubmissionRequest(score, feedback, publishAll, publishAll ? "PUBLISH_ALL" : "PUBLISH_ONE")
                .withReviewVersions(item.getSubmissionVersion(), publishAll ? null : item.getDraftVersion(),
                        publishAll ? item.getDraftBatchVersion() : null);
        rememberInputs(true);
        viewModel.gradeSubmission(assignmentId, item.getStudentId(), request);
    }

    private void onGradePublishedSuccess() {
        Toast.makeText(requireContext(), R.string.toast_grade_published, Toast.LENGTH_SHORT).show();

        // Advance to next student or pop back
        if (currentIndex < submissions.size() - 1) {
            currentIndex++;
            displayStudent(currentIndex);
            var loading = viewModel.getSubmissionsState().getValue();
            setGradeActionsEnabled(loading == null || !loading.isLoading());
        } else {
            NavHostFragment.findNavController(this).popBackStack();
        }
    }

    public static String getInitialFromName(String name) {
        if (TextUtils.isEmpty(name)) return "U";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        String first = parts[0].substring(0, 1);
        String last = parts[parts.length - 1].substring(0, 1);
        return (first + last).toUpperCase();
    }

    public static String extractFileName(String url) {
        if (url == null) return "attachment";
        int lastSlash = url.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash < url.length() - 1) {
            return url.substring(lastSlash + 1);
        }
        return url;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
