package com.ppquang06.uniclassapp.ui.lecturer.classes;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.request.CreateMaterialRequest;
import com.ppquang06.uniclassapp.data.model.response.FileUploadResponse;
import com.ppquang06.uniclassapp.databinding.DialogUploadMaterialBottomSheetBinding;
import com.ppquang06.uniclassapp.ui.common.BaseBottomSheetDialogFragment;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.student.classes.PickFileTypeBottomSheetDialogFragment;
import com.ppquang06.uniclassapp.utils.UriFileMultipartHelper;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;

public class UploadMaterialBottomSheetDialogFragment extends BaseBottomSheetDialogFragment {

    public interface OnMaterialUploadedListener {
        void onMaterialUploaded();
    }

    private static final String ARG_CLASS_ID = "classId";

    private DialogUploadMaterialBottomSheetBinding binding;
    private LecturerManagementViewModel viewModel;
    private String classId = "";
    private OnMaterialUploadedListener listener;
    private String lastPickedFileName = "";
    private String uploadedUrl;

    public static UploadMaterialBottomSheetDialogFragment newInstance(String classId) {
        UploadMaterialBottomSheetDialogFragment fragment = new UploadMaterialBottomSheetDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_CLASS_ID, classId);
        fragment.setArguments(args);
        return fragment;
    }

    public void setOnMaterialUploadedListener(OnMaterialUploadedListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = DialogUploadMaterialBottomSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(LecturerManagementViewModel.class);

        if (getArguments() != null) {
            classId = getArguments().getString(ARG_CLASS_ID, "");
        }

        binding.btnSubmitMaterial.setOnClickListener(v -> submitMaterial());
        binding.btnPickMaterialFile.setOnClickListener(v -> openFilePicker());
        binding.btnClearUploadedFile.setOnClickListener(v -> {
            uploadedUrl = null;
            lastPickedFileName = "";
            binding.tilMaterialUrl.setVisibility(View.VISIBLE);
            binding.btnPickMaterialFile.setText("Chọn tệp đính kèm");
            binding.tvUploadedFileName.setVisibility(View.GONE);
            binding.chipLink.setChecked(true);
            binding.btnClearUploadedFile.setVisibility(View.GONE);
        });
        binding.tilMaterialUrl.setEndIconOnClickListener(v -> openFilePicker());
        binding.chipLink.setOnClickListener(v -> binding.btnClearUploadedFile.performClick());

        if (savedInstanceState != null) {
            uploadedUrl = savedInstanceState.getString("uploadedUrl");
            lastPickedFileName = savedInstanceState.getString("uploadedName", "");
            if (uploadedUrl != null) {
                binding.tilMaterialUrl.setVisibility(View.GONE);
                binding.btnClearUploadedFile.setVisibility(View.VISIBLE);
                binding.btnPickMaterialFile.setText("Đã đính kèm: " + lastPickedFileName);
                binding.tvUploadedFileName.setVisibility(View.VISIBLE);
                binding.tvUploadedFileName.setText("Đã tải lên: " + lastPickedFileName);
            }
        }
        observeViewModel();
    }

    @Override public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("uploadedUrl", uploadedUrl);
        outState.putString("uploadedName", lastPickedFileName);
    }

    private void observeViewModel() {
        viewModel.getUploadFileState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    binding.btnClearUploadedFile.setEnabled(false);
                    binding.chipLink.setEnabled(false);
                    binding.pbSubmitting.setVisibility(View.VISIBLE);
                    binding.btnSubmitMaterial.setEnabled(false);
                    binding.btnPickMaterialFile.setEnabled(false);
                    binding.tvUploadedFileName.setVisibility(View.VISIBLE);
                    binding.tvUploadedFileName.setText(getString(R.string.msg_uploading_file));
                    break;
                case SUCCESS:
                    binding.btnClearUploadedFile.setEnabled(true);
                    binding.chipLink.setEnabled(true);
                    binding.pbSubmitting.setVisibility(View.GONE);
                    binding.btnSubmitMaterial.setEnabled(true);
                    binding.btnPickMaterialFile.setEnabled(true);
                    FileUploadResponse data = state.getData();
                    if (data != null) {
                        uploadedUrl = data.getFileUrl();
                        binding.etMaterialUrl.setText("");
                        binding.tilMaterialUrl.setVisibility(View.GONE);
                        binding.btnClearUploadedFile.setVisibility(View.VISIBLE);
                        binding.tilMaterialUrl.setError(null);
                        String resolvedName = !lastPickedFileName.isEmpty() ? lastPickedFileName : data.getFileName();
                        binding.tvUploadedFileName.setText("Đã tải lên: " + resolvedName);
                        binding.btnPickMaterialFile.setText("Đổi tệp đã chọn");
                    }
                    viewModel.resetUploadFileState();
                    if (getContext() != null) {
                        Toast.makeText(requireContext(), "Tải tệp lên thành công", Toast.LENGTH_SHORT).show();
                    }
                    break;
                case ERROR:
                    binding.btnClearUploadedFile.setEnabled(true);
                    binding.chipLink.setEnabled(true);
                    binding.pbSubmitting.setVisibility(View.GONE);
                    binding.btnSubmitMaterial.setEnabled(true);
                    binding.btnPickMaterialFile.setEnabled(true);
                    binding.tvUploadedFileName.setVisibility(View.GONE);
                    String msg = state.getMessage() != null && !state.getMessage().trim().isEmpty()
                            ? state.getMessage() : "Tải tệp lên thất bại";
                    viewModel.resetUploadFileState();
                    if (getContext() != null) {
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                    break;
                case IDLE:
                    break;
            }
        });

        viewModel.getCreateMaterialState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    binding.pbSubmitting.setVisibility(View.VISIBLE);
                    binding.btnSubmitMaterial.setEnabled(false);
                    break;
                case SUCCESS:
                    handleComplete();
                    break;
                case ERROR:
                    binding.pbSubmitting.setVisibility(View.GONE);
                    binding.btnSubmitMaterial.setEnabled(true);
                    String msg = state.getMessage() != null && !state.getMessage().trim().isEmpty()
                            ? state.getMessage() : getString(R.string.network_error);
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
        sheet.setOnFilePickedListener(this::uploadMaterialFile);
        sheet.show(getChildFragmentManager(), "PickMaterialFileTypeSheet");
    }

    private void uploadMaterialFile(@NonNull Uri uri, @NonNull String fileName) {
        if (!isAdded() || getContext() == null || binding == null) return;

        uploadedUrl = null;
        binding.tilMaterialUrl.setVisibility(View.VISIBLE);
        binding.etMaterialUrl.setText("");
        binding.btnClearUploadedFile.setVisibility(View.GONE);
        lastPickedFileName = fileName;

        if (binding.etMaterialTitle.getText() == null || binding.etMaterialTitle.getText().toString().trim().isEmpty()) {
            binding.etMaterialTitle.setText(fileName);
        }

        autoSelectChipByFileName(fileName);

        try {
            MultipartBody.Part filePart = UriFileMultipartHelper.createMultipartPart(requireContext(), uri, "file");
            RequestBody folderPart = UriFileMultipartHelper.createFolderRequestBody("materials");
            viewModel.uploadFile(filePart, folderPart);
        } catch (Exception e) {
            binding.pbSubmitting.setVisibility(View.GONE);
            binding.btnSubmitMaterial.setEnabled(true);
            binding.btnPickMaterialFile.setEnabled(true);
            binding.tvUploadedFileName.setVisibility(View.GONE);
            if (getContext() != null) {
                Toast.makeText(requireContext(), "Không thể đọc tệp đã chọn: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void autoSelectChipByFileName(@NonNull String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".pdf")) {
            binding.chipPdf.setChecked(true);
        } else if (lower.endsWith(".doc") || lower.endsWith(".docx")) {
            binding.chipDocx.setChecked(true);
        } else if (lower.endsWith(".ppt") || lower.endsWith(".pptx")) {
            binding.chipPptx.setChecked(true);
        } else if (lower.endsWith(".xls") || lower.endsWith(".xlsx")) {
            binding.chipExcel.setChecked(true);
        } else { binding.chipOther.setChecked(true); }
    }

    private void submitMaterial() {
        String title = binding.etMaterialTitle.getText() != null ? binding.etMaterialTitle.getText().toString().trim() : "";
        String url = uploadedUrl != null ? uploadedUrl : (binding.etMaterialUrl.getText() != null ? binding.etMaterialUrl.getText().toString().trim() : "");

        boolean hasError = false;
        if (title.isEmpty()) {
            binding.tilMaterialTitle.setError(getString(R.string.err_required_field));
            hasError = true;
        } else {
            binding.tilMaterialTitle.setError(null);
        }

        if (url.isEmpty()) {
            binding.tilMaterialUrl.setError(getString(R.string.err_required_field));
            hasError = true;
        } else {
            binding.tilMaterialUrl.setError(null);
        }

        if (hasError || getContext() == null) return;

        String fileType = "PDF";
        int checkedId = binding.chipGroupFileType.getCheckedChipId();
        if (checkedId == R.id.chipDocx) {
            fileType = "DOCX";
        } else if (checkedId == R.id.chipPptx) {
            fileType = "PPTX";
        } else if (checkedId == R.id.chipLink) {
            fileType = "LINK";
        }

        if (uploadedUrl != null && !lastPickedFileName.isEmpty()) {
            int dot = lastPickedFileName.lastIndexOf('.');
            if (dot >= 0) fileType = lastPickedFileName.substring(dot + 1).toUpperCase(java.util.Locale.ROOT);
        } else { fileType = "LINK"; }
        CreateMaterialRequest request = new CreateMaterialRequest(title, url, fileType, false);
        viewModel.createMaterial(classId, request);
    }

    private void handleComplete() {
        if (!isAdded()) return;
        if (getContext() != null) {
            Toast.makeText(requireContext(), "Đã tải tài liệu lên thành công!", Toast.LENGTH_SHORT).show();
        }
        if (listener != null) {
            listener.onMaterialUploaded();
        }
        dismissAllowingStateLoss();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
