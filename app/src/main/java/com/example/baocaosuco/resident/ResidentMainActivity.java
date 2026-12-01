package com.example.baocaosuco.resident;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.Fragment;
import androidx.appcompat.app.AppCompatDelegate;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import androidx.activity.OnBackPressedCallback;
import com.example.baocaosuco.resident.photo.IncidentPhotoController;
import com.example.baocaosuco.resident.photo.IncidentPhotoProcessor;
import com.example.baocaosuco.resident.photo.IncidentPhotoUiBridge;

import com.example.baocaosuco.MainActivity;
import com.example.baocaosuco.R;
import com.example.baocaosuco.auth.AuthRepositories;
import com.example.baocaosuco.auth.AuthRepository;
import com.example.baocaosuco.auth.LoginActivity;
import com.example.baocaosuco.data.model.User;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class ResidentMainActivity extends AppCompatActivity {

    private IncidentPhotoUiBridge photoBridge;
    private IncidentPhotoUiBridge.Listener photoListener;
    private boolean residentVerified;
    private OnBackPressedCallback formBack;
    private TextView tvGreeting;
    private TextView tvName;
    private TextView tvEmail;
    private int pendingFilterChip;
    private String pendingTarget;
    private static final int TAB_HOME = 0;
    private static final int TAB_FORM = 1;
    private static final int TAB_PENDING = 2;
    private static final int TAB_TRACKING = 3;
    private int selectedTab = TAB_HOME;
    private com.example.baocaosuco.integration.ui.IncidentListUi.PageLoader badgePages;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        photoBridge = new IncidentPhotoUiBridge(this, new IncidentPhotoUiBridge.Listener() {
            @Override public void onBusy(boolean busy) {
                if (photoListener != null) photoListener.onBusy(busy);
            }

            @Override public void onPhotoReady(IncidentPhotoProcessor.PreparedPhoto photo) {
                if (photoListener != null) photoListener.onPhotoReady(photo);
                else photoBridge.clearSelected();
            }

            @Override public void onPhotoCleared() {
                if (photoListener != null) photoListener.onPhotoCleared();
            }

            @Override public void onCancelled(IncidentPhotoController.Source source) {
                if (photoListener != null) photoListener.onCancelled(source);
            }

            @Override public void onPickerError(IncidentPhotoController.Source source,
                                               IncidentPhotoController.Error error) {
                if (photoListener != null) photoListener.onPickerError(source, error);
            }

            @Override public void onProcessingError(IncidentPhotoProcessor.Failure error) {
                if (photoListener != null) photoListener.onProcessingError(error);
            }
        });
        setContentView(R.layout.ui_resident_main);
        formBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { switchToHome(); }
        };
        getOnBackPressedDispatcher().addCallback(this, formBack);
        // After a rotation the tab is derived from the restored fragment.
        syncChrome(tabOf(getSupportFragmentManager().findFragmentById(R.id.fragment_container)));

        IncidentUiText.applyInsets(this, findViewById(R.id.main));
        findViewById(R.id.btn_header_back).setOnClickListener(
                v -> getOnBackPressedDispatcher().onBackPressed());
        if (getResources().getConfiguration().screenHeightDp < 600
                || getResources().getConfiguration().fontScale >= 1.3f) {
            View avatar = findViewById(R.id.iv_header_avatar);
            ((View) avatar.getParent()).setVisibility(View.GONE);
            // The title names the screen; the welcome line is dropped on compact screens.
            findViewById(R.id.welcome_text).setVisibility(View.GONE);
            View header = findViewById(R.id.container_merged_header);
            int vertical = Math.round(12 * getResources().getDisplayMetrics().density);
            header.setPaddingRelative(header.getPaddingStart(), vertical, header.getPaddingEnd(), vertical);
        }
        View theme = findViewById(R.id.theme_toggle_button);
        theme.setOnClickListener(v -> {
            int mask = getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            AppCompatDelegate.setDefaultNightMode(mask == android.content.res.Configuration.UI_MODE_NIGHT_YES
                    ? AppCompatDelegate.MODE_NIGHT_NO : AppCompatDelegate.MODE_NIGHT_YES);
        });
        tvGreeting = findViewById(R.id.welcome_text);
        tvName = findViewById(R.id.tv_header_resident_name);
        tvEmail = findViewById(R.id.tv_header_resident_email);

        String initialName = getIntent().getStringExtra("displayName");
        setGreetingText(initialName);

        findViewById(R.id.btn_profile_retry).setOnClickListener(v -> loadProfile());
        loadProfile();

        ImageButton btnLogout = findViewById(R.id.logout_button);
        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.profile_logout)
                    .setMessage(R.string.account_logout_confirm)
                    .setNegativeButton(R.string.account_cancel, null)
                    .setPositiveButton(R.string.profile_logout, (d, w) -> logout())
                    .show());
        }

        View navHome = findViewById(R.id.nav_item_home);
        View navCreate = findViewById(R.id.nav_item_projects);
        View btnCameraFab = findViewById(R.id.btn_camera_fab);

        if (navHome != null) {
            navHome.setOnClickListener(v -> switchToHome());
        }
        navCreate.setOnClickListener(v -> switchToCreateIncident());
        com.example.baocaosuco.integration.ui.UiMotion.press(navCreate, true);
        findViewById(R.id.nav_item_pending).setOnClickListener(v -> showPending());
        findViewById(R.id.nav_item_tracking).setOnClickListener(v -> showTracking());
        badgePages = new com.example.baocaosuco.integration.ui.IncidentListUi.PageLoader(
                new com.example.baocaosuco.data.repository.FirebaseIncidentRepository().residentPages(),
                new com.example.baocaosuco.integration.ui.IncidentListUi.PageLoader.Listener() {
                    @Override public void onPage(java.util.List<com.example.baocaosuco.data.incident.IncidentSnapshot> rows,
                                                 boolean hasMore, boolean loading) {
                        if (selectedTab == TAB_PENDING) return;
                        com.google.firebase.auth.FirebaseUser user =
                                com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
                        String uid = user == null ? null : user.getUid();
                        PendingCountStore.shared().update(uid, PendingConfirmations.count(rows, uid));
                        refreshPendingBadge();
                    }

                    @Override public void onError(java.util.List<com.example.baocaosuco.data.incident.IncidentSnapshot> rows,
                                                  com.example.baocaosuco.data.repository.IncidentRepository.Error error) {
                        // Keep the last known number; the bar must never break because of the badge.
                    }
                });
        refreshPendingBadge();
        findViewById(R.id.nav_item_profile).setOnClickListener(v -> {
            if (residentVerified) {
                startActivity(new Intent(this, ResidentProfileActivity.class));
            }
        });
        if (btnCameraFab != null) {
            btnCameraFab.setOnClickListener(v -> switchToCreateIncident());
        }

        if (savedInstanceState == null) {
            switchToHome();
        }
    }

    private void setGreetingText(String name) {
        if (tvGreeting == null) return;
        String safeName = (name != null) ? name.trim() : "";
        tvGreeting.setText(getString(R.string.resident_welcome) + " " + safeName);
    }

    public void switchToHome() {
        Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (content instanceof CreateIncidentFragment
                && (((CreateIncidentFragment) content).isSubmitting() || photoBridge.isBusy())) return;
        if (content instanceof ResidentListFragment) return;
        photoBridge.clearSelected();
        syncChrome(TAB_HOME);
        loadFragment(new ResidentListFragment());
    }

    /** The "Xác nhận" tab: the resident's own Hoàn tất incidents waiting for Đồng ý / Chưa xong. */
    public void showPending() {
        Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (content instanceof ResidentPendingFragment) return;
        if (content instanceof CreateIncidentFragment
                && (((CreateIncidentFragment) content).isSubmitting() || photoBridge.isBusy())) return;
        photoBridge.clearSelected();
        syncChrome(TAB_PENDING);
        loadFragment(new ResidentPendingFragment());
    }

    /** The "Theo dõi" tab: the resident's open incidents with their deadline countdown. */
    public void showTracking() {
        Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (content instanceof ResidentTrackingFragment) return;
        if (content instanceof CreateIncidentFragment
                && (((CreateIncidentFragment) content).isSubmitting() || photoBridge.isBusy())) return;
        photoBridge.clearSelected();
        syncChrome(TAB_TRACKING);
        loadFragment(new ResidentTrackingFragment());
    }

    /** Draws the count kept by {@link PendingCountStore}; the store only holds a number. */
    void refreshPendingBadge() {
        TextView badge = findViewById(R.id.tv_nav_pending_badge);
        View item = findViewById(R.id.nav_item_pending);
        if (badge == null || item == null) return;
        com.google.firebase.auth.FirebaseUser user =
                com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        int count = PendingCountStore.shared().countFor(user == null ? null : user.getUid());
        String text = PendingCountStore.badgeText(count);
        badge.setText(text);
        badge.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        item.setContentDescription(count > 0
                ? getString(R.string.nav_pending_description, count) : getString(R.string.nav_pending));
    }

    /**
     * The account screen asks, via the running instance, to show the incident list with one
     * filter. This only records the request: no role check, no sign-out, no recreation.
     */
    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        int chip = intent.getIntExtra(com.example.baocaosuco.integration.ui.AccountScreen.EXTRA_OPEN_FILTER, 0);
        if (chip != 0) {
            pendingFilterChip = chip;
            intent.removeExtra(com.example.baocaosuco.integration.ui.AccountScreen.EXTRA_OPEN_FILTER);
        }
        String target = intent.getStringExtra(com.example.baocaosuco.integration.ui.AccountScreen.EXTRA_OPEN_TARGET);
        if (target != null) {
            pendingTarget = target;
            intent.removeExtra(com.example.baocaosuco.integration.ui.AccountScreen.EXTRA_OPEN_TARGET);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Applied here, not in onNewIntent: fragment transactions are not allowed after the
        // activity state was saved while another screen was on top.
        if (pendingFilterChip != 0) {
            int chip = pendingFilterChip;
            pendingFilterChip = 0;
            showHomeWithFilter(chip);
        }
        if (pendingTarget != null) {
            String target = pendingTarget;
            pendingTarget = null;
            if (com.example.baocaosuco.integration.ui.AccountScreen.TARGET_PENDING.equals(target)) {
                showPending();
            } else if (com.example.baocaosuco.integration.ui.AccountScreen.TARGET_TRACKING.equals(target)) {
                showTracking();
            } else if (com.example.baocaosuco.integration.ui.AccountScreen.TARGET_CREATE.equals(target)) {
                switchToCreateIncident();
            }
        }
        refreshPendingBadge();
        // Keep the bar's number fresh from the same pager the list uses.
        badgePages.restart();
    }

    @Override
    protected void onPause() {
        badgePages.clear();
        super.onPause();
    }

    private void showHomeWithFilter(int chipId) {
        Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (content instanceof CreateIncidentFragment
                && (((CreateIncidentFragment) content).isSubmitting() || photoBridge.isBusy())) return;
        photoBridge.clearSelected();
        syncChrome(TAB_HOME);
        loadFragment(ResidentListFragment.withFilter(chipId));
    }

    public void switchToCreateIncident() {
        if (!residentVerified || selectedTab == TAB_FORM) return;
        syncChrome(TAB_FORM);
        loadFragment(new CreateIncidentFragment());
    }

    private static int tabOf(Fragment content) {
        if (content instanceof CreateIncidentFragment) return TAB_FORM;
        if (content instanceof ResidentPendingFragment) return TAB_PENDING;
        if (content instanceof ResidentTrackingFragment) return TAB_TRACKING;
        return TAB_HOME;
    }

    /**
     * Marks the selected bottom tab. The system Back button returns to Trang chủ from both the
     * report form and the Xác nhận tab; on Trang chủ it keeps its normal behaviour. The camera
     * item keeps its original selected state (selected only while the form is open).
     */
    private void syncChrome(int tab) {
        selectedTab = tab;
        boolean home = tab == TAB_HOME;
        boolean form = tab == TAB_FORM;
        boolean pending = tab == TAB_PENDING;
        boolean tracking = tab == TAB_TRACKING;
        formBack.setEnabled(!home);
        findViewById(R.id.nav_item_home).setSelected(home);
        findViewById(R.id.nav_item_projects).setSelected(form);
        findViewById(R.id.nav_item_pending).setSelected(pending);
        findViewById(R.id.nav_item_tracking).setSelected(tracking);
        int trackingColor = ContextCompat.getColor(this, tracking ? R.color.d_brand_ink : R.color.d_ink);
        ((ImageView) findViewById(R.id.iv_nav_tracking)).setColorFilter(trackingColor);
        ((TextView) findViewById(R.id.tv_nav_tracking)).setTextColor(trackingColor);
        findViewById(R.id.dot_nav_tracking).setVisibility(View.GONE);
        int homeColor = ContextCompat.getColor(this, home ? R.color.d_brand_ink : R.color.d_ink);
        ((ImageView) findViewById(R.id.iv_nav_home)).setColorFilter(homeColor);
        ((TextView) findViewById(R.id.tv_nav_home)).setTextColor(homeColor);
        int pendingColor = ContextCompat.getColor(this, pending ? R.color.d_brand_ink : R.color.d_ink);
        ((ImageView) findViewById(R.id.iv_nav_pending)).setColorFilter(pendingColor);
        ((TextView) findViewById(R.id.tv_nav_pending)).setTextColor(pendingColor);
        findViewById(R.id.dot_nav_home).setVisibility(View.GONE);
        findViewById(R.id.dot_nav_projects).setVisibility(View.GONE);
        findViewById(R.id.dot_nav_pending).setVisibility(View.GONE);
        fitNavigationLabels(tab);
        findViewById(R.id.btn_header_back).setVisibility(home ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.title_text)).setText(home ? R.string.header_title_home
                : form ? R.string.header_title_form : pending ? R.string.header_title_pending
                : R.string.header_title_tracking);
    }

    /** Very large text: only the selected tab keeps its label; the others keep their content description. */
    private void fitNavigationLabels(int tab) {
        boolean large = getResources().getConfiguration().fontScale > 1.3f;
        boolean narrow = getResources().getConfiguration().screenWidthDp <= 360;
        int[][] items = {{R.id.nav_item_home, R.id.tv_nav_home, TAB_HOME},
                {R.id.nav_item_tracking, R.id.tv_nav_tracking, TAB_TRACKING},
                {R.id.nav_item_projects, R.id.tv_nav_projects, TAB_FORM},
                {R.id.nav_item_pending, R.id.tv_nav_pending, TAB_PENDING},
                {R.id.nav_item_profile, R.id.tv_nav_profile, -1}};
        for (int[] item : items) {
            TextView label = findViewById(item[1]);
            if (label == null) continue;
            View holder = findViewById(item[0]);
            if (narrow && item[0] != R.id.nav_item_projects) {
                int inset = getResources().getDimensionPixelSize(R.dimen.spacing_xs);
                holder.setPaddingRelative(inset, holder.getPaddingTop(), inset, holder.getPaddingBottom());
            }
            if (holder.getContentDescription() == null || holder.getContentDescription().length() == 0) {
                holder.setContentDescription(label.getText());
            }
            // Large text: icons only (the pill marks the selected tab, content descriptions name them),
            // so no label is clipped and the bar keeps one height.
            label.setVisibility(large ? View.GONE : View.VISIBLE);
            // Icon only: centre it in the pill instead of leaving it on the label line.
            if (holder instanceof android.widget.LinearLayout) {
                ((android.widget.LinearLayout) holder).setGravity(large
                        ? android.view.Gravity.CENTER : android.view.Gravity.CENTER_HORIZONTAL | android.view.Gravity.BOTTOM);
            }
        }
    }

    IncidentPhotoUiBridge photoBridge() { return photoBridge; }

    boolean isResidentVerified() { return residentVerified; }

    void setPhotoListener(IncidentPhotoUiBridge.Listener listener) { photoListener = listener; }

    @Override
    protected void onDestroy() {
        photoListener = null;
        photoBridge.close();
        super.onDestroy();
    }

    private void loadFragment(Fragment fragment) {
        androidx.fragment.app.FragmentTransaction transaction =
                getSupportFragmentManager().beginTransaction();
        if (com.example.baocaosuco.integration.ui.UiMotion.enabled(this)) {
            transaction.setCustomAnimations(R.anim.ui_fade_in, R.anim.ui_fade_out);
        }
        transaction.replace(R.id.fragment_container, fragment).commit();
    }

    private void loadProfile() {
        findViewById(R.id.panel_profile_error).setVisibility(View.GONE);
        AuthRepositories.get(this).getCurrentUser(new AuthRepository.Callback<User>() {
            @Override
            public void onSuccess(User user) {
                if (isFinishing() || isDestroyed()) return;
                if (com.example.baocaosuco.integration.ui.ProfileGate.afterRead(user != null,
                        user == null ? null : user.getRole(), User.ROLE_RESIDENT)
                        != com.example.baocaosuco.integration.ui.ProfileGate.Outcome.OK) {
                    redirectToMain();
                    return;
                }
                residentVerified = true;
                Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
                if (content instanceof CreateIncidentFragment) {
                    ((CreateIncidentFragment) content).refreshPhotoAccess();
                }
                {
                    String shown = com.example.baocaosuco.integration.ui.DisplayNameUi.friendly(
                            user.getDisplayName(), user.getEmail(), getString(R.string.profile_role_resident));
                    setGreetingText(shown);
                    tvName.setText(shown);
                }
                if (user.getEmail() != null) {
                    tvEmail.setText(user.getEmail());
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                // A failed read (network, timeout) keeps the user here with a retry; the
                // wrong-role and missing-profile cases above still go back as before.
                if (com.example.baocaosuco.integration.ui.ProfileGate.afterError()
                        == com.example.baocaosuco.integration.ui.ProfileGate.Outcome.RETRY) {
                    showProfileError();
                }
            }
        });
    }

    private void showProfileError() {
        findViewById(R.id.panel_profile_error).setVisibility(View.VISIBLE);
    }

    private void redirectToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void logout() {
        com.example.baocaosuco.manager.HandlerSuggestionStore.shared().clear();
        PendingCountStore.shared().clear();
        AuthRepositories.get(this).signOut();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    /** A read-only destination shared by the two role shells. */
    public static final class AccountProfileDialog extends DialogFragment {
        private static final String TAG = "own-account-profile";
        private static final String ROLE = "role";
        private int generation;

        public static void open(AppCompatActivity activity, String role) {
            FragmentManager fragments = activity.getSupportFragmentManager();
            if (fragments.isStateSaved() || fragments.findFragmentByTag(TAG) != null) return;
            Bundle arguments = new Bundle();
            arguments.putString(ROLE, role);
            AccountProfileDialog profile = new AccountProfileDialog();
            profile.setArguments(arguments);
            profile.showNow(fragments, TAG);
        }

        @NonNull
        @Override
        public Dialog onCreateDialog(Bundle state) {
            return new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.account_profile_title)
                    .setMessage(R.string.account_profile_loading)
                    .setNegativeButton(R.string.account_profile_close, null)
                    .setNeutralButton(R.string.account_profile_retry, null)
                    .create();
        }

        @Override
        public void onStart() {
            super.onStart();
            AlertDialog dialog = (AlertDialog) requireDialog();
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> load(dialog));
            load(dialog);
        }

        @Override
        public void onStop() {
            generation++;
            ((AlertDialog) requireDialog()).setMessage(getText(R.string.account_profile_loading));
            super.onStop();
        }

        private void load(AlertDialog dialog) {
            int request = ++generation;
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
            dialog.setMessage(getText(R.string.account_profile_loading));

            String uid = activeUid();
            if (uid == null) {
                showError(dialog);
                return;
            }

            String role = requireArguments().getString(ROLE);
            AuthRepositories.get(requireContext()).getCurrentUser(new AuthRepository.Callback<User>() {
                @Override
                public void onSuccess(User user) {
                    if (request != generation || !isAdded() || !dialog.isShowing()) return;
                    if (user == null || !uid.equals(activeUid()) || !uid.equals(user.getUid())
                            || role == null || !role.equals(user.getRole())) {
                        showError(dialog);
                        return;
                    }
                    int roleLabel = User.ROLE_MANAGER.equals(role) ? R.string.account_profile_manager
                            : R.string.account_profile_resident;
                    dialog.setMessage(getString(R.string.account_profile_details,
                            valueOrDash(user.getDisplayName()), valueOrDash(user.getEmail()),
                            getString(roleLabel)));
                }

                @Override
                public void onError(String message) {
                    if (request == generation && isAdded() && dialog.isShowing()) showError(dialog);
                }
            });
        }

        private void showError(AlertDialog dialog) {
            dialog.setMessage(getText(R.string.account_profile_error));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
        }

        private static String activeUid() {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            return user == null ? null : user.getUid();
        }

        private static String valueOrDash(String value) {
            return value == null || value.trim().isEmpty() ? "—" : value;
        }
    }
}
