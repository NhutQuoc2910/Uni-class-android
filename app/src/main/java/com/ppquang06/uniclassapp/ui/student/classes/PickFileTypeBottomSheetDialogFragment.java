package com.ppquang06.uniclassapp.ui.student.classes;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.ppquang06.uniclassapp.databinding.DialogPickFileTypeBottomSheetBinding;
import com.ppquang06.uniclassapp.ui.common.BaseBottomSheetDialogFragment;
import com.ppquang06.uniclassapp.utils.UriFileMultipartHelper;

public class PickFileTypeBottomSheetDialogFragment extends BaseBottomSheetDialogFragment {

    public interface OnFilePickedListener {
        void onFilePicked(@NonNull Uri uri, @NonNull String fileName);
    }

    public interface OnFileSelectedListener {
        void onFileSelected(@NonNull String fileName, @NonNull String fileUrl);
    }

    private DialogPickFileTypeBottomSheetBinding binding;
    private OnFilePickedListener pickedListener;
    private OnFileSelectedListener selectedListener;
    private ActivityResultLauncher<String[]> filePickerLauncher;
    private String[] allowedMimeTypes;

    public static PickFileTypeBottomSheetDialogFragment newInstance() {
        return new PickFileTypeBottomSheetDialogFragment();
    }

    public void setOnFilePickedListener(@Nullable OnFilePickedListener listener) {
        this.pickedListener = listener;
    }

    public void setOnFileSelectedListener(@Nullable OnFileSelectedListener listener) {
        this.selectedListener = listener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) allowedMimeTypes = savedInstanceState.getStringArray("allowedMimeTypes");
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument() {
                    @NonNull @Override public android.content.Intent createIntent(@NonNull android.content.Context context, @NonNull String[] input) {
                        android.content.Intent intent = super.createIntent(context, input);
                        if (input.length == 1) intent.setType(input[0]);
                        return intent;
                    }
                },
                this::handleFileUriSelected
        );
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = DialogPickFileTypeBottomSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Hide demo mock file button in real picker flow
        binding.btnPickDemoFile.setVisibility(View.GONE);

        binding.optPdf.setOnClickListener(v -> launchPicker("application/pdf"));
        binding.optWord.setOnClickListener(v -> chooseExactType(new String[]{"DOC", "DOCX"}, new String[]{"application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"}));
        binding.optZip.setOnClickListener(v -> chooseExactType(new String[]{"ZIP", "RAR", "7Z"}, new String[]{"application/zip", "application/vnd.rar", "application/x-7z-compressed"}));
        binding.optImage.setOnClickListener(v -> chooseExactType(new String[]{"JPG", "PNG", "GIF", "WEBP", "HEIC", "HEIF"}, new String[]{"image/jpeg", "image/png", "image/gif", "image/webp", "image/heic", "image/heif"}));
        binding.optExcel.setOnClickListener(v -> chooseExactType(new String[]{"XLS", "XLSX"}, new String[]{"application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"}));
        binding.optPowerPoint.setOnClickListener(v -> chooseExactType(new String[]{"PPT", "PPTX"}, new String[]{"application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation"}));
        binding.optText.setOnClickListener(v -> launchPicker("text/plain"));
    }

    private void chooseExactType(String[] labels, String[] types) {
        new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Chọn định dạng tệp")
                .setItems(labels, (dialog, which) -> launchPicker(types[which])).show();
    }

    private void launchPicker(String... mimeTypes) {
        allowedMimeTypes = mimeTypes;
        try {
            filePickerLauncher.launch(mimeTypes);
        } catch (Exception e) {
            if (getContext() != null) {
                Toast.makeText(requireContext(), "Không thể mở bộ chọn tệp", Toast.LENGTH_SHORT).show();
            }
            dismissAllowingStateLoss();
        }
    }

    private void handleFileUriSelected(Uri uri) {
        if (uri != null) {
            String rawFileName = UriFileMultipartHelper.getFileName(getContext(), uri);
            String mimeType = UriFileMultipartHelper.getMimeType(getContext(), uri);
            if (allowedMimeTypes != null && java.util.Arrays.stream(allowedMimeTypes).noneMatch(
                    allowed -> mimeMatches(allowed, mimeType))) {
                Toast.makeText(requireContext(), "Tệp không đúng định dạng đã chọn", Toast.LENGTH_SHORT).show();
                return;
            }
            String fileName = rawFileName;
            String fileUrl = uri.toString();

            if (pickedListener != null) {
                pickedListener.onFilePicked(uri, fileName);
            }
            if (selectedListener != null) {
                selectedListener.onFileSelected(fileName, fileUrl);
            }
            dismissAllowingStateLoss();
        }
    }

    static boolean mimeMatches(String allowed, String actual) {
        if (actual == null) return false;
        if (allowed.equalsIgnoreCase(actual)) return true;
        if ("application/zip".equals(allowed)) return "application/x-zip-compressed".equals(actual) || "application/x-zip".equals(actual);
        if ("application/vnd.rar".equals(allowed)) return "application/x-rar-compressed".equals(actual) || "application/x-rar".equals(actual);
        if ("image/jpeg".equals(allowed)) return "image/jpg".equals(actual);
        return false;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArray("allowedMimeTypes", allowedMimeTypes);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
