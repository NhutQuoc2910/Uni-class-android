package com.ppquang06.uniclassapp;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.ppquang06.uniclassapp.ui.common.notifications.SystemNotificationNavigation;
import com.ppquang06.uniclassapp.utils.RoleRouter;
import com.ppquang06.uniclassapp.utils.SessionManager;
import com.ppquang06.uniclassapp.utils.StoredFileDownloader;

public class MainActivity extends AppCompatActivity {

    private static final String LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK";
    private static final String LAN_REQUESTED = "demoLocalNetworkPermissionRequested";
    private static final String ASKING_LAN = "askingDemoLocalNetworkPermission";
    private final Handler splashHandler = new Handler(Looper.getMainLooper());
    private boolean askingLocalNetwork;
    private AlertDialog localNetworkDialog;
    private final Runnable navigateRunnable = this::navigateWhenReady;
    private final ActivityResultLauncher<String> localNetworkRequest = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> resumeAfterLocalNetworkPrompt());
    private final ActivityResultLauncher<Intent> localNetworkSettings = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), ignored -> resumeAfterLocalNetworkPrompt());

    private void navigateWhenReady() {
        if (isFinishing() || isDestroyed() || askingLocalNetwork) return;
        if (requiresDemoLocalNetwork() && ContextCompat.checkSelfPermission(this, LOCAL_NETWORK_PERMISSION)
                != PackageManager.PERMISSION_GRANTED) {
            showLocalNetworkPrompt();
            return;
        }
        if (SessionManager.getInstance(MainActivity.this).isLoggedIn()) {
            RoleRouter.navigateToHomeByRole(MainActivity.this);
        } else {
            Intent intent = new Intent(MainActivity.this, LoginActivity.class);
            SystemNotificationNavigation.copyRequest(getIntent(), intent);
            startActivity(intent);
            finish();
        }
    }

    private boolean requiresDemoLocalNetwork() {
        return BuildConfig.DEBUG && Build.VERSION.SDK_INT >= 37
                && isLocalNetworkHost(Uri.parse(BuildConfig.BASE_URL).getHost());
    }

    static boolean isLocalNetworkHost(String host) {
        if (host == null) return false;
        if ("localhost".equalsIgnoreCase(host)) return true;
        if (host.startsWith("[") || host.contains(":")) {
            String address = host.replace("[", "").replace("]", "").toLowerCase(java.util.Locale.ROOT);
            return address.startsWith("fc") || address.startsWith("fd") || address.startsWith("fe80:")
                    || address.equals("::1");
        }
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return false;
        try {
            int[] octets = new int[4];
            for (int i = 0; i < octets.length; i++) {
                octets[i] = Integer.parseInt(parts[i]);
                if (octets[i] < 0 || octets[i] > 255) return false;
            }
            return octets[0] == 10 || octets[0] == 127
                    || octets[0] == 172 && octets[1] >= 16 && octets[1] <= 31
                    || octets[0] == 192 && octets[1] == 168
                    || octets[0] == 169 && octets[1] == 254;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void showLocalNetworkPrompt() {
        if (localNetworkDialog != null && localNetworkDialog.isShowing()) return;
        boolean useSettings = getPreferences(MODE_PRIVATE).getBoolean(LAN_REQUESTED, false)
                && !shouldShowRequestPermissionRationale(LOCAL_NETWORK_PERMISSION);
        localNetworkDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.demo_local_network_title)
                .setMessage(useSettings ? R.string.demo_local_network_settings : R.string.demo_local_network_message)
                .setPositiveButton(useSettings ? R.string.attendance_app_settings : R.string.demo_local_network_grant,
                        (dialog, which) -> {
                            askingLocalNetwork = true;
                            if (useSettings) {
                                localNetworkSettings.launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", getPackageName(), null)));
                            } else {
                                getPreferences(MODE_PRIVATE).edit().putBoolean(LAN_REQUESTED, true).apply();
                                localNetworkRequest.launch(LOCAL_NETWORK_PERMISSION);
                            }
                        })
                .setNegativeButton(R.string.dialog_cancel, (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish())
                .show();
    }

    private void resumeAfterLocalNetworkPrompt() {
        askingLocalNetwork = false;
        splashHandler.post(navigateRunnable);
    }

    boolean acceptsNotificationRequests() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!acceptsNotificationRequests()) SystemNotificationNavigation.clearRequest(getIntent());
        askingLocalNetwork = savedInstanceState != null && savedInstanceState.getBoolean(ASKING_LAN);
        StoredFileDownloader.cleanExpired(this);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        splashHandler.postDelayed(navigateRunnable, 1000);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!acceptsNotificationRequests()) SystemNotificationNavigation.clearRequest(intent);
        setIntent(intent);
        splashHandler.removeCallbacks(navigateRunnable);
        splashHandler.post(navigateRunnable);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(ASKING_LAN, askingLocalNetwork);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        splashHandler.removeCallbacks(navigateRunnable);
        if (localNetworkDialog != null) localNetworkDialog.dismiss();
    }
}
