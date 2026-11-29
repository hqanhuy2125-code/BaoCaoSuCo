package com.example.baocaosuco.integration.ui;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.pm.PackageInfoCompat;

import com.example.baocaosuco.R;
import com.example.baocaosuco.auth.AuthRepositories;
import com.example.baocaosuco.auth.AuthRepository;
import com.example.baocaosuco.auth.LoginActivity;
import com.example.baocaosuco.data.model.User;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Read-only account screen shared by both roles. It only shows what {@link User} already holds
 * (name, email, role, creation date when present) plus the light/dark switch, the app version
 * and a confirmed sign-out. It performs no write. As in the former profile dialog, data is shown
 * only when the active uid and the expected role match; otherwise the fields stay on "—".
 */
public final class AccountScreen {
    private AccountScreen() { }

    public static void attach(AppCompatActivity activity, String expectedRole) {
        TextView initial = activity.findViewById(R.id.acc_initial);
        TextView name = activity.findViewById(R.id.acc_name);
        TextView email = activity.findViewById(R.id.acc_email);
        TextView role = activity.findViewById(R.id.acc_role);
        TextView created = activity.findViewById(R.id.acc_created);
        String dash = activity.getString(R.string.profile_dash);
        for (TextView field : new TextView[]{initial, name, email, role, created}) field.setText(dash);

        bindAppearanceAndVersion(activity);
        activity.findViewById(R.id.btn_acc_logout).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.profile_logout)
                        .setMessage(R.string.account_logout_confirm)
                        .setNegativeButton(R.string.account_cancel, null)
                        .setPositiveButton(R.string.profile_logout, (d, w) -> signOutAndLeave(activity))
                        .show());

        FirebaseUser active = FirebaseAuth.getInstance().getCurrentUser();
        final String uid = active == null ? null : active.getUid();
        if (uid == null) return;
        AuthRepositories.get(activity).getCurrentUser(new AuthRepository.Callback<User>() {
            @Override
            public void onSuccess(User user) {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                FirebaseUser now = FirebaseAuth.getInstance().getCurrentUser();
                if (user == null || now == null || !uid.equals(now.getUid())
                        || !uid.equals(user.getUid()) || expectedRole == null
                        || !expectedRole.equals(user.getRole())) return;
                name.setText(valueOrDash(user.getDisplayName(), dash));
                email.setText(valueOrDash(user.getEmail(), dash));
                role.setText(activity.getString(User.ROLE_MANAGER.equals(expectedRole)
                        ? R.string.profile_role_manager : R.string.profile_role_resident));
                initial.setText(initialOf(user.getDisplayName(), dash));
                if (user.getCreatedAt() != null) {
                    created.setText(activity.getString(R.string.account_created_on,
                            new SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"))
                                    .format(new Date(user.getCreatedAt().toDate().getTime()))));
                }
            }

            @Override
            public void onError(String message) { }
        });
    }

    private static void bindAppearanceAndVersion(AppCompatActivity activity) {
        MaterialSwitch theme = activity.findViewById(R.id.switch_acc_theme);
        theme.setChecked((activity.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES);
        theme.setOnCheckedChangeListener((button, checked) -> AppCompatDelegate.setDefaultNightMode(
                checked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO));
        ((TextView) activity.findViewById(R.id.acc_version)).setText(versionText(activity));
    }

    private static void signOutAndLeave(AppCompatActivity activity) {
        com.example.baocaosuco.manager.HandlerSuggestionStore.shared().clear();
        AuthRepositories.get(activity).signOut();
        Intent intent = new Intent(activity, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }

    private static String versionText(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return context.getString(R.string.account_version, info.versionName,
                    PackageInfoCompat.getLongVersionCode(info));
        } catch (PackageManager.NameNotFoundException e) {
            return context.getString(R.string.profile_dash);
        }
    }

    private static String valueOrDash(String value, String dash) {
        return value == null || value.trim().isEmpty() ? dash : value;
    }

    static String initialOf(String displayName, String fallback) {
        if (displayName == null || displayName.trim().isEmpty()) return fallback;
        String trimmed = displayName.trim();
        int end = trimmed.offsetByCodePoints(0, 1);
        return trimmed.substring(0, end).toUpperCase(Locale.ROOT);
    }
}
