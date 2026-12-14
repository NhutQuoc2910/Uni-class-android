package com.ppquang06.uniclassapp.ui.student.classes;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.request.SubmitAssignmentRequest;
import com.ppquang06.uniclassapp.data.model.response.AssignmentDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.FileUploadResponse;
import com.ppquang06.uniclassapp.databinding.FragmentStudentAssignmentDetailBinding;
import com.ppquang06.uniclassapp.ui.common.UiBadgeHelper;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.utils.StoredFileDownloader;
import com.ppquang06.uniclassapp.utils.UriFileMultipartHelper;

import java.util.Locale;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;

public class StudentAssignmentDetailFragment extends Fragment {

    public static final String ARG_ASSIGNMENT_ID = "assignmentId";
    public static final String ARG_ASSIGNMENT_TITLE = "assignmentTitle";
    public static final String ARG_CLASS_NAME = "className";

    public static final int STATE_OPEN = 1;
    public static final int STATE_DUE_SOON = 2;
    public static final int STATE_OVERDUE = 3;
    public static final int STATE_FILE_CHOSEN = 4;
    public static final int STATE_SUBMITTED = 5;

    private FragmentStudentAssignmentDetailBinding binding;
    private StudentAssignmentViewModel viewModel;

    private String assignmentId;
    private String assignmentTitle;
    private String className;

    private AssignmentDetailResponse currentDetail;
    private String selectedFileName;
    private String selectedFileUrl;
    private boolean isUploadingFile = false;

    public static int resolveAssignmentVisualState(boolean submitted, String deadlineIso, boolean hasChosenFile, long nowMillis) {
        if (submitted && !hasChosenFile) {
            return STATE_SUBMITTED;
        }
        if (hasChosenFile) {
            return STATE_FILE_CHOSEN;
        }
        UiBadgeHelper.Status badgeStatus = UiBadgeHelper.resolveAssignmentStatus(submitted, deadlineIso, nowMillis);
        if (badgeStatus == UiBadgeHelper.Status.OVERDUE) {
            return STATE_OVERDUE;
        }
        if (badgeStatus == UiBadgeHelper.Status.DUE_SOON) {
            return STATE_DUE_SOON;
        }
        return STATE_OPEN;
    }

    public static int getFileIconRes(String fileName) {
        if (fileName == null) return R.drawable.ic_file_document;
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) return R.drawable.ic_file_pdf;
        if (lower.endsWith(".doc") || lower.endsWith(".docx")) return R.drawable.ic_file_word;
        if (lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".7z")) return R.drawable.ic_file_zip;
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) return R.drawable.ic_file_image;
        return R.drawable.ic_file_document;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentAssignmentDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(StudentAssignmentViewModel.class);

        if (savedInstanceState != null) {
            selectedFileName = savedInstanceState.getString("selectedFileName");
            selectedFileUrl = savedInstanceState.getString("selectedFileUrl");
        }
        readArguments();
        setupTopAppBar();
        setupListeners();
        observeViewModel();
        loadAssignmentDetail();
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("selectedFileName", selectedFileName);
        out.putString("selectedFileUrl", selectedFileUrl);
    }

    private void readArguments() {
        Bundle args = getArguments();
        if (args != null) {
            assignmentId = args.getString(ARG_ASSIGNMENT_ID, "");
            assignmentTitle = args.getString(ARG_ASSIGNMENT_TITLE, "");
            className = args.getString(ARG_CLASS_NAME, "");
        }
    }

    private void setupTopAppBar() {
        binding.topAppBar.tvTitle.setText(R.string.assignment_detail_title);
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);

        binding.topAppBar.ivBack.setOnClickListener(v -> {
            try {
                Navigation.findNavController(v).navigateUp();
            } catch (Exception e) {
                if (getActivity() != null) {
                    getActivity().onBackPressed();
                }
            }
        });
    }

    private void setupListeners() {
        binding.swipeRefresh.setColorSchemeResources(R.color.color_primary);
        binding.swipeRefresh.setOnRefreshListener(this::loadAssignmentDetail);

        binding.layoutDropzone.setOnClickListener(v -> openFilePicker());

        binding.ivRemoveSelectedFile.setOnClickListener(v -> {
            viewModel.resetUploadFileState();
            selectedFileName = null;
            selectedFileUrl = null;
            isUploadingFile = false;
            renderState();
        });

        binding.btnSubmit.setOnClickListener(v -> performSubmitAssignment());

        binding.btnResubmit.setOnClickListener(v -> openFilePicker());
    }

    private void observeViewModel() {
        viewModel.getAssignmentDetailState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            if (state.isAccessUnavailable()) {
                leaveUnavailableAssignment();
                return;
            }
            switch (state.getStatus()) {
                case LOADING:
                    binding.swipeRefresh.setRefreshing(true);
                    break;
                case SUCCESS:
                    binding.swipeRefresh.setRefreshing(false);
                    if (state.getData() != null) {
                        currentDetail = state.getData();
                        renderState();
                    }
                    break;
                case ERROR:
                    binding.swipeRefresh.setRefreshing(false);
                    String msg = state.getMessage() != null ? state.getMessage() : "Không thể tải chi tiết bài tập";
                    if (getContext() != null) {
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                    break;
                case IDLE:
                    break;
            }
        });

        viewModel.getUploadFileState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    isUploadingFile = true;
                    renderState();
                    break;
                case SUCCESS:
                    isUploadingFile = false;
                    FileUploadResponse data = state.getData();
                    if (data != null && StoredFileDownloader.hasFile(data.getFileUrl())) {
                        selectedFileUrl = data.getFileUrl();
                        if (data.getFileName() != null && !data.getFileName().isBlank()) {
                            selectedFileName = data.getFileName();
                        }
                        Toast.makeText(requireContext(), R.string.material_upload_success, Toast.LENGTH_SHORT).show();
                    } else {
                        selectedFileUrl = null;
                        selectedFileName = null;
                        Toast.makeText(requireContext(), R.string.material_upload_failed, Toast.LENGTH_SHORT).show();
                    }
                    viewModel.resetUploadFileState();
                    renderState();
                    break;
                case ERROR:
                    isUploadingFile = false;
                    viewModel.resetUploadFileState();
                    selectedFileName = null;
                    selectedFileUrl = null;
                    renderState();
                    String msg = state.getMessage() != null ? state.getMessage() : "Tải tệp lên máy chủ thất bại";
                    if (getContext() != null) {
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                    break;
                case IDLE:
                    break;
            }
        });

        viewModel.getSubmitAssignmentState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            if (state.isAccessUnavailable()) {
                leaveUnavailableAssignment();
                return;
            }
            switch (state.getStatus()) {
                case LOADING:
                    binding.pbUploadProgress.setVisibility(View.VISIBLE);
                    binding.btnSubmit.setEnabled(false);
                    break;
                case SUCCESS:
                    binding.pbUploadProgress.setVisibility(View.GONE);
                    binding.btnSubmit.setEnabled(true);
                    Toast.makeText(requireContext(), R.string.assignment_submit_success, Toast.LENGTH_SHORT).show();
                    if (state.getData() != null) {
                        currentDetail = state.getData();
                    }
                    selectedFileName = null;
                    selectedFileUrl = null;
                    isUploadingFile = false;
                    viewModel.resetSubmitAssignmentState();
                    renderState();
                    break;
                case ERROR:
                    binding.pbUploadProgress.setVisibility(View.GONE);
                    binding.btnSubmit.setEnabled(true);
                    String msg = state.getMessage() != null ? state.getMessage() : "Nộp bài thất bại. Vui lòng thử lại.";
                    if (getContext() != null) {
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                    break;
                case IDLE:
                    break;
            }
        });
    }

    private void openFilePicker() {
        PickFileTypeBottomSheetDialogFragment sheet = PickFileTypeBottomSheetDialogFragment.newInstance();
        sheet.setOnFilePickedListener(this::handleFilePicked);
        sheet.show(getChildFragmentManager(), "PickFileTypeBottomSheet");
    }

    private void handleFilePicked(@NonNull Uri uri, @NonNull String fileName) {
        if (getContext() == null) return;
        viewModel.resetUploadFileState();
        selectedFileName = fileName;
        selectedFileUrl = null;
        isUploadingFile = true;
        renderState();
        uploadSelectedFile(uri);
    }

    private void uploadSelectedFile(@NonNull Uri uri) {
        if (getContext() == null) return;
        try {
            MultipartBody.Part filePart = UriFileMultipartHelper.createMultipartPart(requireContext(), uri, "file");
            RequestBody folderPart = UriFileMultipartHelper.createFolderRequestBody("submissions");
            viewModel.uploadFile(filePart, folderPart);
        } catch (Exception e) {
            isUploadingFile = false;
            selectedFileName = null;
            selectedFileUrl = null;
            renderState();
            if (getContext() != null) {
                Toast.makeText(requireContext(), "Không thể đọc tệp đã chọn: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void leaveUnavailableAssignment() {
        viewModel.resetUploadFileState();
        currentDetail = null;
        selectedFileName = null;
        selectedFileUrl = null;
        binding.swipeRefresh.setVisibility(View.GONE);
        Toast.makeText(requireContext(), R.string.assignment_access_unavailable, Toast.LENGTH_SHORT).show();
        Navigation.findNavController(binding.getRoot()).navigateUp();
    }

    private void loadAssignmentDetail() {
        if (getContext() == null || assignmentId == null || assignmentId.trim().isEmpty()) {
            if (binding != null) {
                binding.swipeRefresh.setRefreshing(false);
            }
            if (getContext() != null) {
                Toast.makeText(requireContext(), "Mã bài tập không hợp lệ", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        viewModel.loadAssignmentDetail(assignmentId);
    }

    private void performSubmitAssignment() {
        if (isUploadingFile) {
            Toast.makeText(requireContext(), "Đang tải tệp lên máy chủ, vui lòng đợi giây lát", Toast.LENGTH_SHORT).show();
            return;
        }
        if (selectedFileUrl == null || selectedFileUrl.trim().isEmpty()) {
            Toast.makeText(requireContext(), "Vui lòng chọn tệp bài làm trước khi nộp", Toast.LENGTH_SHORT).show();
            return;
        }

        SubmitAssignmentRequest request = new SubmitAssignmentRequest(selectedFileUrl, selectedFileName);
        viewModel.submitAssignment(assignmentId, request);
    }

    private void renderState() {
        if (binding == null || currentDetail == null) return;

        // 1. Header Card Info
        String resolvedClass = currentDetail.getClassName() != null && !currentDetail.getClassName().isEmpty()
                ? currentDetail.getClassName() : className;
        binding.tvClassName.setText(resolvedClass != null ? resolvedClass : "");

        String resolvedTitle = currentDetail.getTitle() != null && !currentDetail.getTitle().isEmpty()
                ? currentDetail.getTitle() : assignmentTitle;
        binding.tvAssignmentTitle.setText(resolvedTitle != null ? resolvedTitle : "");

        // Deadline Badge & Due Date
        long nowMillis = System.currentTimeMillis();
        boolean isSubmitted = currentDetail.isSubmitted();
        UiBadgeHelper.Status badgeStatus = UiBadgeHelper.resolveAssignmentStatus(isSubmitted, currentDetail.getDeadline(), nowMillis);
        String badgeLabel = UiBadgeHelper.getAssignmentStatusLabel(badgeStatus);
        UiBadgeHelper.applyBadge(binding.tvDeadlineBadge, badgeStatus, badgeLabel);

        String formattedDue = UiBadgeHelper.formatIsoDateShort(currentDetail.getDeadline());
        if (!formattedDue.isEmpty()) {
            binding.tvDueDateText.setText(getString(R.string.assignment_due_prefix, formattedDue));
        } else {
            binding.tvDueDateText.setText("");
        }

        // 2. Banner Logic (Overdue / Due soon)
        if (!isSubmitted && badgeStatus == UiBadgeHelper.Status.OVERDUE) {
            binding.bannerWarningOrOverdue.getRoot().setVisibility(View.VISIBLE);
            binding.bannerWarningOrOverdue.tvBannerTitle.setText(R.string.assignment_warning_overdue);
            binding.bannerWarningOrOverdue.tvBannerSubtitle.setText("Hệ thống đã khóa hoặc ghi nhận bài nộp muộn.");
            binding.bannerWarningOrOverdue.btnBannerAction.setVisibility(View.GONE);
            binding.bannerWarningOrOverdue.ivBannerIcon.setImageResource(R.drawable.ic_info_outline);
        } else if (!isSubmitted && badgeStatus == UiBadgeHelper.Status.DUE_SOON) {
            binding.bannerWarningOrOverdue.getRoot().setVisibility(View.VISIBLE);
            binding.bannerWarningOrOverdue.tvBannerTitle.setText(R.string.assignment_warning_due_soon);
            binding.bannerWarningOrOverdue.tvBannerSubtitle.setText("Vui lòng hoàn thành và nộp bài trước hạn chót.");
            binding.bannerWarningOrOverdue.btnBannerAction.setVisibility(View.GONE);
            binding.bannerWarningOrOverdue.ivBannerIcon.setImageResource(R.drawable.ic_info_outline);
        } else {
            binding.bannerWarningOrOverdue.getRoot().setVisibility(View.GONE);
        }

        // 3. Submission Section
        boolean hasChosenFile = selectedFileName != null && !selectedFileName.trim().isEmpty();

        String submittedUrl = currentDetail.getSubmittedFileUrl();
        boolean hasSubmittedFile = isSubmitted && StoredFileDownloader.hasFile(submittedUrl);
        binding.layoutSubmittedFile.setVisibility(hasSubmittedFile ? View.VISIBLE : View.GONE);
        if (hasSubmittedFile) {
            String submittedName = (currentDetail.getSubmittedFileName() != null ? currentDetail.getSubmittedFileName() : extractFileNameFromUrl(submittedUrl));
            binding.tvSubmittedFileName.setText(submittedName);
            binding.ivSubmittedFileIcon.setImageResource(getFileIconRes(submittedName));
            binding.layoutSubmittedFile.setOnClickListener(v ->
                    StoredFileDownloader.open(this, submittedUrl, this::loadAssignmentDetail));
        } else {
            binding.layoutSubmittedFile.setOnClickListener(null);
        }

        if (isSubmitted && !hasChosenFile) {
            // State 5: Submitted
            binding.layoutDropzone.setVisibility(View.GONE);
            binding.layoutSelectedFile.setVisibility(View.GONE);

            String formattedSubmittedAt = UiBadgeHelper.formatIsoDateShort(currentDetail.getSubmittedAt());
            if (!formattedSubmittedAt.isEmpty()) {
                binding.tvSubmittedAt.setText(getString(R.string.assignment_submitted_at_prefix, formattedSubmittedAt));
            } else {
                binding.tvSubmittedAt.setText("Đã nộp thành công");
            }

            // Grading Result
            if (currentDetail.getScore() == null) {
                binding.tvGradingStatus.setVisibility(View.VISIBLE);
                binding.layoutScoreAndFeedback.setVisibility(View.GONE);
            } else {
                binding.tvGradingStatus.setVisibility(View.GONE);
                binding.layoutScoreAndFeedback.setVisibility(View.VISIBLE);
                binding.tvScoreValue.setText(String.format(Locale.getDefault(), "%.1f / 10", currentDetail.getScore()));
                String feedback = currentDetail.getFeedback();
                if (feedback != null && !feedback.trim().isEmpty()) {
                    binding.tvLecturerFeedback.setText(getString(R.string.assignment_feedback_prefix, feedback));
                } else {
                    binding.tvLecturerFeedback.setText("Chưa có nhận xét chi tiết từ giảng viên.");
                }
            }

            // Bottom Buttons
            binding.btnSubmit.setVisibility(View.GONE);
            binding.btnResubmit.setVisibility(View.VISIBLE);

        } else if (hasChosenFile) {
            // State 4: File Chosen (Ready to submit / resubmit)
            binding.layoutDropzone.setVisibility(View.GONE);
            binding.layoutSelectedFile.setVisibility(View.VISIBLE);
            binding.tvSelectedFileName.setText(selectedFileName);
            binding.ivSelectedFileIcon.setImageResource(getFileIconRes(selectedFileName));

            if (isSubmitted) {
                binding.btnSubmit.setText(R.string.btn_resubmit_assignment);
            } else {
                binding.btnSubmit.setText(R.string.btn_submit_assignment);
            }

            binding.btnSubmit.setVisibility(View.VISIBLE);
            if (isUploadingFile) {
                binding.pbUploadProgress.setVisibility(View.VISIBLE);
                binding.btnSubmit.setEnabled(false);
                binding.tvSelectedFileMeta.setText("Đang tải tệp lên...");
            } else {
                binding.pbUploadProgress.setVisibility(View.GONE);
                binding.btnSubmit.setEnabled(selectedFileUrl != null && !selectedFileUrl.trim().isEmpty());
                binding.tvSelectedFileMeta.setText(selectedFileUrl != null ? "Sẵn sàng nộp bài" : "");
            }
            binding.btnResubmit.setVisibility(View.GONE);

        } else {
            // State 1, 2, or 3: Not submitted & No file chosen
            binding.layoutDropzone.setVisibility(View.VISIBLE);
            binding.layoutSelectedFile.setVisibility(View.GONE);
            binding.pbUploadProgress.setVisibility(View.GONE);

            binding.btnSubmit.setVisibility(View.VISIBLE);
            binding.btnSubmit.setText(R.string.btn_submit_assignment);
            binding.btnSubmit.setEnabled(false); // Disabled until file chosen
            binding.btnResubmit.setVisibility(View.GONE);
        }

        // 4. Requirement Card & Attachment
        String desc = currentDetail.getDescription();
        if (desc != null && !desc.trim().isEmpty()) {
            binding.tvAssignmentDescription.setText(desc);
            binding.tvAssignmentDescription.setVisibility(View.VISIBLE);
        } else {
            binding.tvAssignmentDescription.setText("Không có yêu cầu mô tả chi tiết.");
        }

        String attachmentUrl = currentDetail.getAttachmentUrl();
        if (attachmentUrl != null && !attachmentUrl.trim().isEmpty()) {
            binding.layoutAttachment.setVisibility(View.VISIBLE);
            String attName = (currentDetail.getAttachmentFileName() != null ? currentDetail.getAttachmentFileName() : extractFileNameFromUrl(attachmentUrl));
            binding.tvAttachmentName.setText(attName != null && !attName.isEmpty() ? attName : getString(R.string.assignment_attachment_title));
            binding.layoutAttachment.setOnClickListener(v ->
                    StoredFileDownloader.open(this, attachmentUrl, this::loadAssignmentDetail));
        } else {
            binding.layoutAttachment.setVisibility(View.GONE);
        }
    }

    private String extractFileNameFromUrl(String url) {
        if (url == null || url.trim().isEmpty()) {
            return "tep_dinh_kem.pdf";
        }
        String clean = url.trim();
        int slashIndex = clean.lastIndexOf('/');
        if (slashIndex != -1 && slashIndex < clean.length() - 1) {
            String name = clean.substring(slashIndex + 1);
            int qIndex = name.indexOf('?');
            return qIndex != -1 ? name.substring(0, qIndex) : name;
        }
        return clean;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
