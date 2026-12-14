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
import com.ppquang06.uniclassapp.ui.student.classes.PickFileTypeBottomSheetDialogFragment;
import com.ppquang06.uniclassapp.utils.UriFileMultipartHelper;
import com.ppquang06.uniclassapp.utils.StoredFileDownloader;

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
    private String pendingFileName;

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
        binding.btnClearUploadedFile.setOnClickListener(v -> clearUpload());
        binding.tilMaterialUrl.setEndIconOnClickListener(v -> openFilePicker());
        binding.chipLink.setOnClickListener(v -> {
            if (!isCreatingMaterial()) clearUpload();
        });

        if (savedInstanceState != null) {
            uploadedUrl = savedInstanceState.getString("uploadedUrl");
            lastPickedFileName = savedInstanceState.getString("uploadedName", "");
            if (!viewModel.getUploadFileState().getValue().isIdle()) {
                pendingFileName = savedInstanceState.getString("pendingName");
            }
        }
        renderUpload(false);
        observeViewModel();
    }

    @Override public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("uploadedUrl", uploadedUrl);
        outState.putString("uploadedName", lastPickedFileName);
        outState.putString("pendingName", pendingFileName);
    }

    private void observeViewModel() {
        viewModel.getUploadFileState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    renderUpload(true);
                    break;
                case SUCCESS:
                    FileUploadResponse result = state.getData();
                    if (result != null && StoredFileDownloader.hasFile(result.getFileUrl())) {
                        applyUploadedFile(result);
                    } else {
                        Toast.makeText(requireContext(), R.string.material_upload_failed, Toast.LENGTH_SHORT).show();
                    }
                    finishUpload();
                    break;
                case ERROR:
                    String message = state.getMessage();
                    Toast.makeText(requireContext(), message == null || message.isBlank()
                            ? getString(R.string.material_upload_failed) : message, Toast.LENGTH_SHORT).show();
                    finishUpload();
                    break;
                case IDLE:
                    break;
            }
        });

        viewModel.getCreateMaterialState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    binding.btnPickMaterialFile.setEnabled(false);
                    binding.btnClearUploadedFile.setEnabled(false);
                    binding.chipGroupFileType.setEnabled(false);
                    binding.pbSubmitting.setVisibility(View.VISIBLE);
                    binding.btnSubmitMaterial.setEnabled(false);
                    break;
                case SUCCESS:
                    handleComplete();
                    break;
                case ERROR:
                    binding.btnPickMaterialFile.setEnabled(true);
                    binding.btnClearUploadedFile.setEnabled(true);
                    binding.chipGroupFileType.setEnabled(true);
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

    private boolean isCreatingMaterial() {
        return viewModel.getCreateMaterialState().getValue().isLoading();
    }

    private void openFilePicker() {
        if (isCreatingMaterial()) return;
        PickFileTypeBottomSheetDialogFragment sheet = PickFileTypeBottomSheetDialogFragment.newInstance();
        sheet.setOnFilePickedListener(this::uploadMaterialFile);
        sheet.show(getChildFragmentManager(), "PickMaterialFileTypeSheet");
    }

    private void uploadMaterialFile(@NonNull Uri uri, @NonNull String fileName) {
        if (!isAdded() || getContext() == null || binding == null) return;

        viewModel.resetUploadFileState();
        pendingFileName = fileName;
        try {
            MultipartBody.Part filePart = UriFileMultipartHelper.createMultipartPart(requireContext(), uri, "file");
            RequestBody folderPart = UriFileMultipartHelper.createFolderRequestBody("materials");
            viewModel.uploadFile(filePart, folderPart);
        } catch (Exception e) {
            finishUpload();
            Toast.makeText(requireContext(), getString(R.string.material_file_read_failed, e.getMessage()),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void applyUploadedFile(FileUploadResponse result) {
        String name = result.getFileName();
        lastPickedFileName = name == null || name.isBlank() ? pendingFileName : name;
        if (lastPickedFileName == null) lastPickedFileName = getString(R.string.material_file_selected);
        uploadedUrl = result.getFileUrl();
        binding.etMaterialUrl.setText("");
        binding.tilMaterialUrl.setError(null);
        if (binding.etMaterialTitle.getText() == null || binding.etMaterialTitle.getText().toString().isBlank()) {
            binding.etMaterialTitle.setText(lastPickedFileName);
        }
        String type = UriFileMultipartHelper.materialType(lastPickedFileName, result.getFileType());
        if (type != null || binding.chipLink.isChecked()) {
            binding.chipGroupFileType.check(type == null ? R.id.chipOther : chipFor(type));
        }
        Toast.makeText(requireContext(), R.string.material_upload_success, Toast.LENGTH_SHORT).show();
    }

    private int chipFor(String type) {
        switch (type) {
            case "PDF": return R.id.chipPdf;
            case "DOCX": return R.id.chipDocx;
            case "PPTX": return R.id.chipPptx;
            case "XLSX": return R.id.chipExcel;
            default: return R.id.chipOther;
        }
    }

    private void finishUpload() {
        pendingFileName = null;
        viewModel.resetUploadFileState();
        renderUpload(false);
    }

    private void clearUpload() {
        uploadedUrl = null;
        lastPickedFileName = "";
        binding.chipLink.setChecked(true);
        finishUpload();
    }

    private void renderUpload(boolean loading) {
        binding.pbSubmitting.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnSubmitMaterial.setEnabled(!loading);
        binding.tilMaterialUrl.setVisibility(uploadedUrl == null ? View.VISIBLE : View.GONE);
        binding.btnClearUploadedFile.setVisibility(uploadedUrl != null || loading ? View.VISIBLE : View.GONE);
        binding.btnPickMaterialFile.setText(uploadedUrl == null ? R.string.material_choose_file : R.string.material_change_file);
        binding.tvUploadedFileName.setVisibility(uploadedUrl != null || loading ? View.VISIBLE : View.GONE);
        binding.tvUploadedFileName.setText(loading ? getString(R.string.msg_uploading_file)
                : getString(R.string.material_uploaded_name, lastPickedFileName));
    }

    private void submitMaterial() {
        if (pendingFileName != null || isCreatingMaterial()) return;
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

        int checkedId = binding.chipGroupFileType.getCheckedChipId();
        String fileType = "PDF";
        if (checkedId == R.id.chipDocx) fileType = "DOCX";
        else if (checkedId == R.id.chipPptx) fileType = "PPTX";
        else if (checkedId == R.id.chipExcel) fileType = "XLSX";
        else if (checkedId == R.id.chipOther) fileType = "OTHER";
        else if (checkedId == R.id.chipLink) fileType = "LINK";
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
