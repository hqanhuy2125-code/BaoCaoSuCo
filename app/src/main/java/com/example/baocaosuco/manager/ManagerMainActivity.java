package com.example.baocaosuco.manager;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.appcompat.app.AppCompatDelegate;
import com.example.baocaosuco.integration.ui.IncidentUiText;

import com.example.baocaosuco.MainActivity;
import com.example.baocaosuco.R;
import com.example.baocaosuco.auth.AuthRepositories;
import com.example.baocaosuco.auth.AuthRepository;
import com.example.baocaosuco.auth.LoginActivity;
import com.example.baocaosuco.data.model.User;

public class ManagerMainActivity extends AppCompatActivity {

    private TextView tvGreeting;
    private TextView tvName;
    private TextView tvEmail;
    private boolean managerVerified;
    private static final int TAB_LIST = 0;
    private static final int TAB_STATS = 1;
    private static final int TAB_TEAM = 2;
    private int selectedTab = TAB_LIST;
    private androidx.activity.OnBackPressedCallback tabBack;
    private int pendingFilterChip;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.ui_manager_main);

        IncidentUiText.applyInsets(this, findViewById(R.id.main));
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
        findViewById(R.id.btn_header_back).setOnClickListener(
                v -> getOnBackPressedDispatcher().onBackPressed());
        tabBack = new androidx.activity.OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { switchToHome(); }
        };
        getOnBackPressedDispatcher().addCallback(this, tabBack);
        }

        View navHome = findViewById(R.id.nav_item_home);
        if (navHome != null) {
            navHome.setOnClickListener(v -> switchToHome());
        }

        findViewById(R.id.nav_item_stats).setOnClickListener(v -> showStatistics());
        findViewById(R.id.nav_item_team).setOnClickListener(v -> showTeam());
        findViewById(R.id.nav_item_profile).setOnClickListener(v -> {
            if (managerVerified) {
                startActivity(new Intent(this, ManagerProfileActivity.class));
            }
        });
        if (getResources().getConfiguration().fontScale > 1.3f) {
            // The Tài khoản tab opens its own screen and is never "selected" here: icon only.
            View profileLabel = findViewById(R.id.tv_nav_profile);
            if (profileLabel != null) profileLabel.setVisibility(View.GONE);
            findViewById(R.id.nav_item_profile).setContentDescription(getString(R.string.nav_profile));
        }
        if (savedInstanceState == null) switchToHome();
        else styleTabs(savedInstanceState.getInt("manager_tab", TAB_LIST));
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt("manager_tab", selectedTab);
        super.onSaveInstanceState(state);
    }

    /**
     * The account screen asks, via an already-running instance, to show the incident list with
     * one filter. This only records the request: no role check, no sign-out, no recreation.
     */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        int chip = intent == null ? 0
                : intent.getIntExtra(com.example.baocaosuco.integration.ui.AccountScreen.EXTRA_OPEN_FILTER, 0);
        if (chip != 0) {
            pendingFilterChip = chip;
            intent.removeExtra(com.example.baocaosuco.integration.ui.AccountScreen.EXTRA_OPEN_FILTER);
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
            openIncidents(chip);
        }
    }

    private void showStatistics() {
        Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        styleTabs(TAB_STATS);
        if (!(content instanceof ManagerDashboardFragment)) {
            loadFragment(new ManagerDashboardFragment());
        }
    }

    private void showTeam() {
        Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        styleTabs(TAB_TEAM);
        if (!(content instanceof ManagerTeamFragment)) {
            loadFragment(new ManagerTeamFragment());
        }
    }

    /** Opens the incident tab with the given filter chip (e.g. Quá hạn) selected. */
    public void openIncidents(int chipId) {
        showListNavigation();
        loadFragment(ManagerListFragment.withFilter(chipId));
    }

    private void styleTabs(int tab) {
        selectedTab = tab;
        if (tabBack != null) tabBack.setEnabled(tab != TAB_LIST);
        findViewById(R.id.btn_header_back).setVisibility(tab == TAB_LIST ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.title_text)).setText(tab == TAB_STATS ? R.string.header_title_stats
                : tab == TAB_TEAM ? R.string.header_title_team : R.string.manager_title);
        styleNavigationItem(R.id.nav_item_home, R.id.iv_nav_home, R.id.tv_nav_home, R.id.dot_nav_home, tab == TAB_LIST);
        styleNavigationItem(R.id.nav_item_stats, R.id.iv_nav_stats, R.id.tv_nav_stats, R.id.dot_nav_stats, tab == TAB_STATS);
        styleNavigationItem(R.id.nav_item_team, R.id.iv_nav_team, R.id.tv_nav_team, R.id.dot_nav_team, tab == TAB_TEAM);
    }

    public void showListNavigation() {
        styleTabs(TAB_LIST);
    }

    private void styleNavigationItem(int item, int icon, int label, int dot, boolean selected) {
        findViewById(item).setSelected(selected);
        // Selected tab: white on the brand pill; the others: ink on the bar. The pill replaces the dot.
        int color = ContextCompat.getColor(this, selected ? R.color.d_brand_ink : R.color.d_ink);
        ((ImageView) findViewById(icon)).setColorFilter(color);
        TextView text = (TextView) findViewById(label);
        text.setTextColor(color);
        // Very large text: only the selected tab keeps its label, the others are named by their
        // content description, so nothing crowds the bar outline.
        boolean large = getResources().getConfiguration().fontScale > 1.3f;
        View tab = findViewById(item);
        if (large && getResources().getConfiguration().screenWidthDp <= 360) {
            int inset = getResources().getDimensionPixelSize(R.dimen.spacing_xs);
            tab.setPaddingRelative(inset, tab.getPaddingTop(), inset, tab.getPaddingBottom());
        }
        tab.setContentDescription(text.getText());
        text.setVisibility(large && !selected ? View.GONE : View.VISIBLE);
        findViewById(dot).setVisibility(View.GONE);
    }

    private void setGreetingText(String name) {
        if (tvGreeting == null) return;
        String safeName = (name != null) ? name.trim() : "";
        tvGreeting.setText(getString(R.string.manager_welcome) + " " + safeName);
    }

    public void switchToHome() {
        showListNavigation();
        Fragment content = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (content instanceof ManagerListFragment) ((ManagerListFragment) content).showAll();
        else loadFragment(new ManagerListFragment());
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
                        user == null ? null : user.getRole(), User.ROLE_MANAGER)
                        != com.example.baocaosuco.integration.ui.ProfileGate.Outcome.OK) {
                    redirectToMain();
                    return;
                }
                managerVerified = true;
                {
                    String shown = com.example.baocaosuco.integration.ui.DisplayNameUi.friendly(
                            user.getDisplayName(), user.getEmail(), getString(R.string.profile_role_manager));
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
        HandlerSuggestionStore.shared().clear();
        com.example.baocaosuco.resident.PendingCountStore.shared().clear();
        AuthRepositories.get(this).signOut();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
