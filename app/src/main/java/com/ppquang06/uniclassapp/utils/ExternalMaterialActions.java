package com.ppquang06.uniclassapp.utils;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;

import com.ppquang06.uniclassapp.R;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;

import okhttp3.HttpUrl;

public final class ExternalMaterialActions extends DialogFragment {
    private ActivityResultLauncher<String> saveDocument;
    private AlertDialog options;

    static void show(Fragment parent, ExternalMaterialDownloader.Result result) {
        if (result.link != null) {
            new AlertDialog.Builder(parent.requireContext())
                    .setMessage(R.string.material_external_link_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.material_open_link, (dialog, which) -> openLink(parent, result.link))
                    .show();
            return;
        }
        var manager = parent.getChildFragmentManager();
        String tag = "externalMaterialActions";
        if (manager.isStateSaved() || manager.findFragmentByTag(tag) != null) return;
        Bundle args = new Bundle();
        args.putString("cacheName", result.file.getName());
        args.putString("displayName", result.displayName);
        args.putString("mime", result.mimeType);
        args.putBoolean("preview", result.canPreview());
        ExternalMaterialActions dialog = new ExternalMaterialActions();
        dialog.setArguments(args);
        dialog.showNow(manager, tag);
    }

    static void openLink(Fragment owner, HttpUrl link) {
        try {
            owner.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link.toString())));
        } catch (ActivityNotFoundException | SecurityException e) {
            StoredFileDownloader.showMessage(owner, R.string.file_open_failed);
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        saveDocument = registerForActivityResult(
                new ActivityResultContracts.CreateDocument(requireArguments().getString("mime")), this::saveTo);
    }

    @NonNull @Override public Dialog onCreateDialog(Bundle state) {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle(requireArguments().getString("displayName"))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.material_download, null);
        if (requireArguments().getBoolean("preview")) builder.setNeutralButton(R.string.material_preview, null);
        options = builder.create();
        options.setOnShowListener(dialog -> {
            options.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                try {
                    saveDocument.launch(requireArguments().getString("displayName"));
                } catch (ActivityNotFoundException | SecurityException e) {
                    StoredFileDownloader.showMessage(this, R.string.material_save_failed);
                }
            });
            if (requireArguments().getBoolean("preview")) {
                options.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> viewFile());
            }
        });
        return options;
    }

    private File cachedFile(Context context) {
        return new File(StoredFileDownloader.cacheDirectory(context), requireArguments().getString("cacheName"));
    }

    private void viewFile() {
        Context context = requireContext();
        try {
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".storagefiles",
                    cachedFile(context), requireArguments().getString("displayName"));
            startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, requireArguments().getString("mime"))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException e) {
            StoredFileDownloader.showMessage(this, R.string.material_viewer_unavailable);
        }
    }

    private void saveTo(Uri destination) {
        if (destination == null || !isAdded()) return;
        Context context = requireContext().getApplicationContext();
        File source = cachedFile(context);
        options.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        StoredFileDownloader.runFileTask(() -> {
            int message;
            try (OutputStream stream = context.getContentResolver().openOutputStream(destination, "w")) {
                if (stream == null) throw new IOException("Could not open save destination");
                Files.copy(source.toPath(), stream);
                message = R.string.material_saved;
            } catch (IOException | SecurityException e) {
                message = R.string.material_save_failed;
            }
            int result = message;
            androidx.core.content.ContextCompat.getMainExecutor(context).execute(() -> {
                Toast.makeText(context, result, Toast.LENGTH_SHORT).show();
                if (isAdded() && result == R.string.material_saved) dismissAllowingStateLoss();
                else if (isAdded() && options != null && options.isShowing()) {
                    options.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                }
            });
        });
    }
}
