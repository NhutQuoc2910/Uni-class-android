package com.ppquang06.uniclassapp.ui.lecturer;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.notifications.SystemNotificationNavigation;
import com.ppquang06.uniclassapp.databinding.ActivityLecturerMainBinding;
import com.ppquang06.uniclassapp.utils.NotificationReadState;
import com.ppquang06.uniclassapp.utils.RealtimeNotificationPoller;
import com.ppquang06.uniclassapp.utils.RoleRouter;
import com.ppquang06.uniclassapp.utils.ThemeHelper;

public class LecturerMainActivity extends AppCompatActivity {

    private ActivityLecturerMainBinding binding;
    private RealtimeNotificationPoller notificationPoller;
    private boolean readReceiverRegistered;
    private final android.content.BroadcastReceiver readReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, android.content.Intent intent) {
            if (notificationPoller != null) notificationPoller.refreshNow();
        }
    };

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {});

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applySavedTheme(this);
        super.onCreate(savedInstanceState);

        if (!RoleRouter.ensureAuthenticatedAndRole(this, true)) {
            return;
        }

        binding = ActivityLecturerMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNavLecturer, (v, insets) -> {
            if (v != null && insets != null) {
                Insets navBarInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(0, 0, 0, navBarInsets.bottom);
            }
            return insets;
        });

        setupNavigation();
        notificationPoller = new RealtimeNotificationPoller(this, false);
        notificationPoller.setBadgeListener(count -> {
            if (count == 0) binding.bottomNavLecturer.removeBadge(R.id.nav_lecturer_notifications);
            else binding.bottomNavLecturer.getOrCreateBadge(R.id.nav_lecturer_notifications).setNumber(count);
        });
        notificationPoller.setFeedListener(() -> sendBroadcast(new android.content.Intent("com.ppquang06.uniclassapp.NOTIFICATION_FEED").setPackage(getPackageName())));
        requestNotificationPermission();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        NavHostFragment navHost = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host_lecturer);
        if (navHost != null) SystemNotificationNavigation.handleIntent(navHost.getNavController(), true, intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (notificationPoller != null) {
            ContextCompat.registerReceiver(this, readReceiver, new android.content.IntentFilter(NotificationReadState.ACTION_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED);
            readReceiverRegistered = true;
            notificationPoller.start();
        }
    }

    @Override
    protected void onStop() {
        if (notificationPoller != null) {
            if (readReceiverRegistered) { unregisterReceiver(readReceiver); readReceiverRegistered = false; }
            notificationPoller.stop();
        }
        super.onStop();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    public void switchToTab(int menuItemId) {
        if (binding != null && binding.bottomNavLecturer != null) {
            binding.bottomNavLecturer.setSelectedItemId(menuItemId);
        }
    }

    private void setupNavigation() {
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_lecturer);
        if (navHostFragment != null) {
            NavController navController = navHostFragment.getNavController();
            NavigationUI.setupWithNavController(binding.bottomNavLecturer, navController);
            binding.bottomNavLecturer.setOnItemReselectedListener(item -> {
                navController.popBackStack(item.getItemId(), false);
            });
            navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
                int id = destination.getId();
                if (id == R.id.nav_lecturer_home
                        || id == R.id.nav_lecturer_classes
                        || id == R.id.nav_lecturer_notifications
                        || id == R.id.nav_lecturer_profile) {
                    binding.bottomNavLecturer.setVisibility(View.VISIBLE);
                } else {
                    binding.bottomNavLecturer.setVisibility(View.GONE);
                }
            });
            SystemNotificationNavigation.handleIntent(navController, true, getIntent());
        }
    }
}
