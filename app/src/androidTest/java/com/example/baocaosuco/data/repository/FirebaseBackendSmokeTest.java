package com.example.baocaosuco.data.repository;

import android.app.Activity;
import android.content.Context;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Looper;
import android.os.Build;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.security.NetworkSecurityPolicy;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.example.baocaosuco.R;
import com.example.baocaosuco.auth.AuthRepository;
import com.example.baocaosuco.auth.FirebaseAuthRepository;
import com.example.baocaosuco.auth.LoginActivity;
import com.example.baocaosuco.auth.RegisterActivity;
import com.example.baocaosuco.data.incident.IncidentHistorySnapshot;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.data.model.User;
import com.example.baocaosuco.manager.ManagerMainActivity;
import com.example.baocaosuco.manager.ManagerProfileActivity;
import com.example.baocaosuco.resident.ResidentMainActivity;
import com.example.baocaosuco.resident.ResidentProfileActivity;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.Source;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

/** A06/A07: opt-in Android SDK tests. Never provisions a Manager or deletes data. */
@RunWith(AndroidJUnit4.class)
public class FirebaseBackendSmokeTest {
    private static final String LIVE_PROJECT = "baocaosuco-c4ccc";
    private static final String DEMO_PROJECT = "demo-baocaosuco-smoke";
    private static boolean defaultEmulatorConnected;
    private final List<Session> sessions = new ArrayList<>();
    private final Properties config = new Properties();
    private Context context;
    private boolean emulator;

    @Before public void configure() throws Exception {
        String mode = InstrumentationRegistry.getArguments().getString("backendSmoke", "off");
        assumeTrue("NOT_RUN: explicitly select backendSmoke=emulator or live",
                mode.equals("emulator") || mode.equals("live"));
        emulator = mode.equals("emulator");
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        // Mat khau chi doc tu file rieng tren thiet bi, khong truyen qua runner arguments.
        File fixture = new File(context.getFilesDir(), "backend-smoke.properties");
        assertTrue("BLOCKED: private backend-smoke.properties missing", fixture.isFile());
        try (FileInputStream input = new FileInputStream(fixture)) { config.load(input); }
        assertEquals("Explicit project acknowledgement required",
                emulator ? DEMO_PROJECT : LIVE_PROJECT, required("projectId"));
        if (!emulator) assertEquals("Live test data writes require acknowledgement",
                "yes", required("allowLiveTestWrites"));
    }

    @After public void closeSessions() throws Exception {
        for (Session session : sessions) {
            session.auth.signOut();
            try { task(session.db.terminate()); }
            finally { session.app.delete(); }
        }
    }

    @Test public void residentRegistrationVerificationAndProfileNavigation() throws Exception {
        FirebaseAuth auth = connectDefaultEmulator();
        String email = "f12-nav-" + UUID.randomUUID() + "@example.test";
        try (ActivityScenario<LoginActivity> ignored = ActivityScenario.launch(LoginActivity.class)) {
            awaitUi(LoginActivity.class, login -> tap(login, R.id.tv_switch_mode));
            awaitUi(RegisterActivity.class, register -> {
                ((TextView) register.findViewById(R.id.et_name)).setText("Local Resident");
                ((TextView) register.findViewById(R.id.et_email)).setText(email);
                ((TextView) register.findViewById(R.id.et_password)).setText(UUID.randomUUID().toString());
                return tap(register, R.id.btn_action);
            });
            awaitUi(LoginActivity.class, login -> isVisible(login, R.id.auth_verification_panel)
                    && enabled(login, R.id.auth_resend_verification));
            String initial = awaitVerificationCode(email, null);
            awaitUi(LoginActivity.class, login -> tap(login, R.id.auth_check_verification));
            awaitUi(LoginActivity.class, login -> isVisible(login, R.id.auth_verification_panel)
                    && enabled(login, R.id.auth_resend_verification));
            screenshot("resident-verification");
            awaitUi(LoginActivity.class, login -> tap(login, R.id.auth_resend_verification));
            task(auth.applyActionCode(awaitVerificationCode(email, initial)));
            awaitUi(LoginActivity.class, login -> tap(login, R.id.auth_check_verification));
            awaitUi(ResidentMainActivity.class, resident -> tap(resident, R.id.nav_item_projects)
                    && resident.findViewById(R.id.nav_item_projects).isSelected());
            awaitUi(ResidentMainActivity.class, resident -> isVisible(resident, R.id.btn_submit_incident));
            awaitUi(ResidentMainActivity.class, resident -> {
                ((ResidentMainActivity) resident).getOnBackPressedDispatcher().onBackPressed();
                return true;
            });
            awaitUi(ResidentMainActivity.class, resident -> !isVisible(resident, R.id.btn_submit_incident)
                    && resident.findViewById(R.id.nav_item_home).isSelected());
            checkProfileNavigation(auth, ResidentMainActivity.class, ResidentProfileActivity.class,
                    email, R.string.account_profile_resident);
            assertNotNull(auth.getCurrentUser());
            assertTrue(auth.getCurrentUser().isEmailVerified());
        } finally {
            auth.signOut();
        }
    }

    @Test public void managerLoginOverdueNavigationAndProfile() throws Exception {
        FirebaseAuth auth = connectDefaultEmulator();
        String email = required("managerEmail");
        try (ActivityScenario<LoginActivity> ignored = ActivityScenario.launch(LoginActivity.class)) {
            awaitUi(LoginActivity.class, login -> {
                ((TextView) login.findViewById(R.id.et_email)).setText(email);
                ((TextView) login.findViewById(R.id.et_password)).setText(required("managerPassword"));
                return tap(login, R.id.btn_action);
            });
            awaitUi(ManagerMainActivity.class, manager -> {
                com.google.android.material.chip.Chip overdue = manager.findViewById(R.id.chip_mgr_overdue);
                if (overdue == null || !overdue.isShown() || !overdue.isEnabled()) return false;
                // A checkable Chip can toggle without a View.OnClickListener.
                if (!overdue.isChecked()) overdue.performClick();
                return overdue.isChecked();
            });
            awaitUi(ManagerMainActivity.class, manager -> tap(manager, R.id.nav_item_home)
                    && manager.findViewById(R.id.nav_item_home).isSelected()
                    && !((com.google.android.material.chip.Chip) manager.findViewById(R.id.chip_mgr_overdue)).isChecked());
            checkProfileNavigation(auth, ManagerMainActivity.class, ManagerProfileActivity.class,
                    email, R.string.account_profile_manager);
        } finally {
            auth.signOut();
        }
    }

    private FirebaseAuth connectDefaultEmulator() {
        assumeTrue("Local synthetic fixture only", emulator);
        assertEquals(DEMO_PROJECT, FirebaseApp.getInstance().getOptions().getProjectId());
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (!defaultEmulatorConnected) {
            String host = config.getProperty("emulatorHost", "localhost");
            assertEquals("Use localhost with adb reverse for UI tests", "localhost", host);
            auth.useEmulator(host, 9099);
            FirebaseFirestore.getInstance().useEmulator(host, 8087);
            defaultEmulatorConnected = true;
        }
        auth.signOut();
        return auth;
    }

    private static void awaitUi(Class<? extends Activity> screen, Predicate<Activity> action) {
        awaitUi(screen, action, 15_000);
    }

    private static void awaitUi(Class<? extends Activity> screen, Predicate<Activity> action, long timeoutMillis) {
        long deadline = SystemClock.elapsedRealtime() + timeoutMillis;
        AtomicInteger matched = new AtomicInteger();
        while (SystemClock.elapsedRealtime() < deadline) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    if (screen.isInstance(activity) && action.test(activity)) {
                        matched.set(1);
                        return;
                    }
                }
            });
            if (matched.get() == 1) return;
            SystemClock.sleep(100);
        }
        fail("Expected UI state was not reached on " + screen.getSimpleName());
    }

    private static boolean isVisible(Activity screen, int id) {
        View view = screen.findViewById(id);
        return view != null && view.isShown();
    }

    private static boolean enabled(Activity screen, int id) {
        return isVisible(screen, id) && screen.findViewById(id).isEnabled();
    }

    private static boolean tap(Activity screen, int id) {
        return enabled(screen, id) && screen.findViewById(id).performClick();
    }

    private static void checkProfileNavigation(FirebaseAuth auth, Class<? extends Activity> shell,
                                               Class<? extends Activity> profile, String email, int role) {
        FirebaseUser before = auth.getCurrentUser();
        assertNotNull("Expected an authenticated fixture before opening the profile", before);
        AtomicReference<Activity> original = new AtomicReference<>();
        awaitUi(shell, activity -> {
            TextView shellEmail = activity.findViewById(R.id.tv_header_resident_email);
            if (!email.contentEquals(shellEmail.getText())) return false;
            original.set(activity);
            return tap(activity, R.id.nav_item_profile);
        });
        awaitUi(profile, activity -> {
            TextView actualEmail = activity.findViewById(R.id.acc_email);
            TextView actualRole = activity.findViewById(R.id.acc_role);
            return actualEmail.isShown() && actualRole.isShown()
                    && email.contentEquals(actualEmail.getText())
                    && activity.getString(role).contentEquals(actualRole.getText());
        });
        awaitUi(profile, activity -> tap(activity, R.id.btn_acc_back));
        awaitUi(shell, activity -> activity == original.get());
        FirebaseUser after = auth.getCurrentUser();
        assertNotNull("Profile Back must keep the authenticated fixture", after);
        assertTrue("Profile Back changed the authenticated UID", before.getUid().equals(after.getUid()));
    }

    private void screenshot(String name) throws Exception {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull("Unable to capture API 37 evidence", bitmap);
        File file = new File(context.getCacheDir(), name + ".png");
        try (FileOutputStream output = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            bitmap.recycle();
        }
    }

    private static String awaitVerificationCode(String email, String previous) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 12000;
        while (SystemClock.elapsedRealtime() < deadline) {
            URL url = new URL("http://localhost:9099/emulator/v1/projects/" + DEMO_PROJECT + "/oobCodes");
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream response = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                for (int read; (read = input.read(buffer)) != -1;) response.write(buffer, 0, read);
                JSONArray codes = new JSONObject(response.toString("UTF-8")).getJSONArray("oobCodes");
                for (int i = 0; i < codes.length(); i++) {
                    JSONObject record = codes.getJSONObject(i);
                    String code = record.getString("oobCode");
                    if (email.equals(record.getString("email"))
                            && "VERIFY_EMAIL".equals(record.getString("requestType"))
                            && !code.equals(previous)) return code;
                }
            } finally {
                connection.disconnect();
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Firebase Auth Emulator did not issue a verification code");
    }

    @Test public void residentRestoresPendingDraftAndReconcilesCommittedWrite() throws Exception {
        assumeTrue("Local synthetic fixture only", emulator);
        assertEquals(DEMO_PROJECT, FirebaseApp.getInstance().getOptions().getProjectId());
        Session resident = session("resident");
        User owner = login(resident, "RESIDENT");
        String id = UUID.randomUUID().toString();
        NewIncidentInput draft = new NewIncidentInput("Draft recovery " + id,
                "Synthetic committed write", "Local fixture", "LOW");
        assertEquals(id, FirebaseBackendSmokeTest.<IncidentSnapshot>repoCall(
                cb -> resident.repo.resident().create(draft, id, cb)).getId());
        File pending = new File(context.getNoBackupFilesDir(), "resident-submit-" + android.net.Uri.encode(owner.getUid()));
        assertTrue("The local fixture account already has a pending draft", pending.createNewFile());
        try (FileOutputStream output = new FileOutputStream(pending)) {
            JSONObject contents = new JSONObject().put("id", id).put("title", draft.getTitle())
                    .put("description", draft.getDescription()).put("location", draft.getLocation())
                    .put("priority", draft.getPriority());
            output.write(contents.toString().getBytes(StandardCharsets.UTF_8));
        }
        FirebaseAuth defaultAuth = connectDefaultEmulator();
        try {
            task(defaultAuth.signInWithEmailAndPassword(required("residentEmail"), required("residentPassword")));
            try (ActivityScenario<ResidentMainActivity> activity = ActivityScenario.launch(ResidentMainActivity.class)) {
                long deadline = SystemClock.elapsedRealtime() + 12000;
                while (pending.isFile() && SystemClock.elapsedRealtime() < deadline) {
                    activity.onActivity(screen -> {
                        View submit = screen.findViewById(R.id.btn_submit_incident);
                        if (submit == null) {
                            screen.switchToCreateIncident();
                        } else if (submit.isEnabled()) {
                            TextView title = screen.findViewById(R.id.et_incident_title);
                            assertEquals("Pending draft should restore the original title", draft.getTitle(),
                                    title.getText().toString());
                            assertFalse("Retry must preserve original input", title.isEnabled());
                            assertTrue(submit.performClick());
                        }
                    });
                    SystemClock.sleep(100);
                }
                assertFalse("No successful UI reconciliation", pending.isFile());
            }
            assertEquals(1, FirebaseBackendSmokeTest.<List<IncidentHistorySnapshot>>repoCall(
                    cb -> resident.repo.resident().historyMine(id, cb)).size());
            List<IncidentSnapshot> records = repoCall(resident.repo.resident()::listMine);
            long count = records.stream().filter(incident -> draft.getTitle().equals(incident.getTitle())).count();
            assertEquals("Duplicate incident after retry", 1L, count);
        } finally {
            defaultAuth.signOut();
            if (pending.isFile()) assertTrue("Local fixture cleanup", pending.delete());
        }
    }

    @Test public void managerReceivesNewReportWithoutReopeningList() throws Exception {
        assumeTrue("Local synthetic fixture only", emulator);
        FirebaseAuth auth = connectDefaultEmulator();
        Session resident = session("resident");
        login(resident, "RESIDENT");
        String title = "Incoming photo audit " + UUID.randomUUID().toString().substring(0, 8);
        try (ActivityScenario<LoginActivity> ignored = ActivityScenario.launch(LoginActivity.class)) {
            awaitUi(LoginActivity.class, login -> {
                ((TextView) login.findViewById(R.id.et_email)).setText(required("managerEmail"));
                ((TextView) login.findViewById(R.id.et_password)).setText(required("managerPassword"));
                return tap(login, R.id.btn_action);
            });
            AtomicReference<Activity> foreground = new AtomicReference<>();
            awaitUi(ManagerMainActivity.class, manager -> {
                if (!visibleText(manager.getWindow().getDecorView(), "Đã hết kết quả")) return false;
                foreground.set(manager);
                ((TextView) manager.findViewById(R.id.et_manager_search)).setText(title);
                return true;
            });
            boolean auditBaseline = auditBaseline();
            String id = UUID.randomUUID().toString();
            NewIncidentInput input = new NewIncidentInput(title, "Local synthetic report", "Local QA", "URGENT");
            assertEquals(id, FirebaseBackendSmokeTest.<IncidentSnapshot>repoCall(
                    cb -> resident.repo.resident().create(input, id, cb)).getId());
            Predicate<Activity> seesNewReport = manager -> manager == foreground.get()
                    && visibleText(manager.findViewById(R.id.rv_manager_incidents), title);
            if (auditBaseline) {
                assertThrows("Baseline should keep the old list while foregrounded", AssertionError.class,
                        () -> awaitUi(ManagerMainActivity.class, seesNewReport, 18_000));
                screenshot("baseline-manager");
                android.util.Log.i("PhotoRepairQA", "Reproduced stale manager list incident=" + id);
                return;
            }
            awaitUi(ManagerMainActivity.class, seesNewReport, 30_000);
            screenshot("photo-repair-manager-incoming");
            android.util.Log.i("PhotoRepairQA", "Manager received local incident=" + id);
        } finally {
            auth.signOut();
        }
    }

    @Test public void galleryReportIsSavedAndPendingPhotoSurvivesReopening() throws Exception {
        verifyPendingPhoto(false);
    }

    @Test public void cameraReportIsSavedAndPendingPhotoSurvivesReopening() throws Exception {
        verifyPendingPhoto(true);
    }

    private void verifyPendingPhoto(boolean camera) throws Exception {
        assumeTrue("Local synthetic fixture only", emulator);
        assumeTrue("Modern picker test uses MediaStore relative paths", Build.VERSION.SDK_INT >= 29);
        assertEquals("disabled", context.getString(R.string.evidence_environment));
        FirebaseAuth auth = connectDefaultEmulator();
        String source = camera ? "camera" : "gallery";
        boolean auditBaseline = auditBaseline();
        Uri media = camera ? null : insertSyntheticGalleryPhoto();
        String title = "Photo audit " + source + " " + UUID.randomUUID().toString().substring(0, 8);
        try {
            task(auth.signInWithEmailAndPassword(required("residentEmail"), required("residentPassword")));
            if (!auth.getCurrentUser().isEmailVerified()) {
                task(auth.getCurrentUser().sendEmailVerification());
                task(auth.applyActionCode(awaitVerificationCode(required("residentEmail"), null)));
                task(auth.getCurrentUser().reload());
            }
            try (ActivityScenario<ResidentMainActivity> screen = ActivityScenario.launch(ResidentMainActivity.class)) {
                awaitUi(ResidentMainActivity.class, page -> tap(page, R.id.nav_item_projects));
                awaitUi(ResidentMainActivity.class, page -> {
                    if (!enabled(page, camera ? R.id.photo_capture : R.id.photo_gallery)) return false;
                    ((TextView) page.findViewById(R.id.et_incident_title)).setText(title);
                    ((TextView) page.findViewById(R.id.et_incident_location)).setText("Local QA");
                    ((TextView) page.findViewById(R.id.et_incident_desc)).setText("Synthetic attachment");
                    return tap(page, camera ? R.id.photo_capture : R.id.photo_gallery);
                });
                if (camera) {
                    clickPicker("take photo", "take picture", "shutter", "capture");
                    clickPicker("done", "use photo", "ok", "confirm");
                } else {
                    clickPicker("photo taken", "b07-qa", "photo-audit");
                    clickPicker("done", "add");
                }
                awaitUi(ResidentMainActivity.class, page -> isVisible(page, R.id.iv_captured_photo)
                        && enabled(page, R.id.btn_submit_incident));
                screenshot((auditBaseline ? "baseline" : "photo-repair") + "-resident-" + source + "-preview");
                awaitUi(ResidentMainActivity.class, page -> tap(page, R.id.btn_submit_incident));
                awaitUi(ResidentMainActivity.class, page -> visibleText(
                        page.findViewById(R.id.incident_form_message),
                        auditBaseline ? "Ảnh chia sẻ chưa được cấu hình" : "Chưa xác nhận ảnh"));
                awaitUi(ResidentMainActivity.class, page -> tap(page, R.id.nav_item_home));
                awaitUi(ResidentMainActivity.class, page -> page.findViewById(R.id.et_search) != null);
                screenshot((auditBaseline ? "baseline" : "photo-repair") + "-resident-home-" + source);
                awaitUi(ResidentMainActivity.class, page -> tap(page, R.id.nav_item_projects));
                if (auditBaseline) {
                    awaitUi(ResidentMainActivity.class, page -> enabled(page, R.id.btn_submit_incident)
                            && !visibleText(page.findViewById(R.id.btn_submit_incident), "Thử gửi lại ảnh")
                            && !isVisible(page, R.id.iv_captured_photo));
                    List<IncidentSnapshot> records = repoCall(new FirebaseIncidentRepository().resident()::listMine);
                    assertEquals(1, records.stream().filter(row -> title.equals(row.getTitle())).count());
                    screenshot("baseline-resident-" + source + "-retry-lost");
                    android.util.Log.i("PhotoRepairQA", "Reproduced pending photo loss after leaving saved report");
                    return;
                }
                awaitUi(ResidentMainActivity.class, page -> visibleText(
                        page.findViewById(R.id.btn_submit_incident), "Thử gửi lại ảnh"));
                screen.recreate();
                awaitUi(ResidentMainActivity.class, page -> tap(page, R.id.btn_submit_incident));
                awaitUi(ResidentMainActivity.class, page -> visibleText(
                        page.findViewById(R.id.incident_form_message), "Chưa xác nhận ảnh"));
                screenshot("photo-repair-resident-" + source + "-pending");

                List<IncidentSnapshot> records = repoCall(new FirebaseIncidentRepository().resident()::listMine);
                IncidentSnapshot incident = records.stream().filter(row -> title.equals(row.getTitle()))
                        .findFirst().orElseThrow(() -> new AssertionError("Missing persisted report"));
                assertEquals(1, records.stream().filter(row -> title.equals(row.getTitle())).count());
                File pending = new File(new File(context.getNoBackupFilesDir(),
                        "reported-photo-" + Uri.encode(auth.getCurrentUser().getUid())), incident.getId() + ".jpg");
                assertTrue("Prepared photo was not retained in private durable storage", pending.isFile());
                Bitmap prepared = android.graphics.BitmapFactory.decodeFile(pending.getAbsolutePath());
                assertNotNull("Prepared file does not decode as an image", prepared);
                prepared.recycle();
                assertEquals(1, FirebaseBackendSmokeTest.<List<IncidentHistorySnapshot>>repoCall(
                        cb -> new FirebaseIncidentRepository().resident().historyMine(incident.getId(), cb)).size());
                android.util.Log.i("PhotoRepairQA", source + " saved local incident=" + incident.getId()
                        + " pendingBytes=" + pending.length());
                awaitUi(ResidentMainActivity.class, page -> {
                    View discard = findVisibleLabel(page.getWindow().getDecorView(), "Bỏ ảnh chờ gửi");
                    return discard != null && discard.performClick();
                });
                onView(withText("Bỏ ảnh")).inRoot(isDialog()).perform(click());
                awaitUi(ResidentMainActivity.class, page -> !pending.isFile()
                        && isVisible(page, R.id.et_search));
                IncidentSnapshot kept = repoCall(cb ->
                        new FirebaseIncidentRepository().resident().getMine(incident.getId(), cb));
                assertEquals(incident.getId(), kept.getId());
            }
        } finally {
            auth.signOut();
            if (media != null) context.getContentResolver().delete(media, null, null);
        }
    }

    private static boolean auditBaseline() {
        return "yes".equals(InstrumentationRegistry.getArguments().getString("photoAuditBaseline"));
    }

    private static View findVisibleLabel(View view, String label) {
        if (!view.isShown()) return null;
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View match = findVisibleLabel(parent.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private Uri insertSyntheticGalleryPhoto() throws Exception {
        ContentValues fields = new ContentValues();
        fields.put(MediaStore.Images.Media.DISPLAY_NAME, "photo-audit-" + UUID.randomUUID() + ".png");
        fields.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        fields.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BaoCaoSuCo-QA");
        Uri media = context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, fields);
        assertNotNull(media);
        Bitmap bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(android.graphics.Color.rgb(35, 126, 174));
        try (OutputStream target = context.getContentResolver().openOutputStream(media)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, target));
        } finally {
            bitmap.recycle();
        }
        return media;
    }

    private void clickPicker(String... labels) {
        long deadline = SystemClock.elapsedRealtime() + 12_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            if (root != null && !context.getPackageName().contentEquals(root.getPackageName())
                    && clickPickerNode(root, labels)) return;
            SystemClock.sleep(100);
        }
        fail("Did not find requested system picker control: " + labels[0]);
    }

    private static boolean clickPickerNode(AccessibilityNodeInfo node, String[] labels) {
        String text = (node.getText() + " " + node.getContentDescription()).toLowerCase(Locale.ROOT);
        for (String label : labels) {
            if (!text.contains(label)) continue;
            for (int depth = 0; node != null && depth < 3; depth++, node = node.getParent()) {
                if (node.isClickable() && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
            return false;
        }
        for (int index = 0; index < node.getChildCount(); index++) {
            AccessibilityNodeInfo child = node.getChild(index);
            if (child != null && clickPickerNode(child, labels)) return true;
        }
        return false;
    }

    private static boolean visibleText(View view, String text) {
        if (view == null || !view.isShown()) return false;
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(text)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup children = (ViewGroup) view;
            for (int index = 0; index < children.getChildCount(); index++) {
                if (visibleText(children.getChildAt(index), text)) return true;
            }
        }
        return false;
    }

    @Test public void cursorPagesAndManagerLookupBeyondFirstFifty() throws Exception {
        assumeTrue("Local synthetic fixture only", emulator);
        Session resident = session("resident");
        Session manager = session("manager");
        Session other = session("otherResident");
        User owner = login(resident, "RESIDENT");
        login(manager, "MANAGER");
        login(other, "RESIDENT");
        String batch = UUID.randomUUID().toString();
        List<String> submitted = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            String id = UUID.randomUUID().toString();
            NewIncidentInput draft = new NewIncidentInput("Cursor " + batch + " " + i,
                    "Synthetic pagination", "Local fixture", "NORMAL");
            FirebaseBackendSmokeTest.<IncidentSnapshot>repoCall(
                    cb -> resident.repo.resident().create(draft, id, cb));
            submitted.add(id);
        }
        String oldest = submitted.get(0);
        IncidentRepository.Page managerFirst = repoCall(cb -> manager.repo.managerPages().load(null, cb));
        assertEquals(50, managerFirst.rows.size());
        assertFalse(contains(managerFirst.rows, oldest));
        assertNotNull(managerFirst.next);
        assertEquals(oldest, FirebaseBackendSmokeTest.<IncidentSnapshot>repoCall(
                cb -> manager.repo.manager().get(oldest, cb)).getId());
        List<IncidentSnapshot> managerRows = collectPages(manager.repo.managerPages(), managerFirst);
        assertTrue("Manager pagination dropped fixture rows",
                managerRows.stream().map(IncidentSnapshot::getId).collect(java.util.stream.Collectors.toSet())
                        .containsAll(submitted));

        IncidentRepository.Page residentFirst = repoCall(cb -> resident.repo.residentPages().load(null, cb));
        assertEquals(20, residentFirst.rows.size());
        assertNotNull(residentFirst.next);
        List<IncidentSnapshot> residentRows = collectPages(resident.repo.residentPages(), residentFirst);
        assertTrue("Resident pagination dropped fixture rows",
                residentRows.stream().map(IncidentSnapshot::getId).collect(java.util.stream.Collectors.toSet())
                        .containsAll(submitted));
        assertTrue(residentRows.stream().allMatch(row -> owner.getUid().equals(row.getResidentId())));
        FirebaseBackendSmokeTest.<IncidentRepository.Page>assertRepoError(IncidentRepository.Error.PERMISSION_DENIED,
                cb -> other.repo.residentPages().load(residentFirst.next, cb));
    }

    private static List<IncidentSnapshot> collectPages(IncidentRepository.PageSource source,
                                                        IncidentRepository.Page first) throws Exception {
        List<IncidentSnapshot> rows = new ArrayList<>(first.rows);
        IncidentRepository.Page page = first;
        for (int i = 0; i < 10 && page.next != null; i++) {
            IncidentRepository.PageCursor cursor = page.next;
            page = repoCall(cb -> source.load(cursor, cb));
            rows.addAll(page.rows);
        }
        assertNull("Expected pagination to exhaust the small local dataset", page.next);
        assertEquals("Cursor returned duplicate incident IDs", rows.size(),
                rows.stream().map(IncidentSnapshot::getId).distinct().count());
        return rows;
    }

    @Test public void residentLoginProfileAndAuthorization() throws Exception {
        Session resident = session("resident");
        User user = login(resident, "RESIDENT");
        assertEquals(user.getUid(), authCall(resident.authRepo::getCurrentUser).getUid());
        DocumentSnapshot before = task(resident.db.collection("users").document(user.getUid())
                .get(Source.SERVER));
        assertProfile(before, user.getUid(), "RESIDENT");
        String originalName = before.getString("displayName");
        try {
            task(before.getReference().update("displayName", "A06 Smoke Resident"));
            DocumentSnapshot renamed = task(before.getReference().get(Source.SERVER));
            assertEquals("A06 Smoke Resident", renamed.getString("displayName"));
            assertEquals("A06 Smoke Resident",
                    authCall(resident.authRepo::getCurrentUser).getDisplayName());
            denied(before.getReference().update("role", "MANAGER"));
            assertProfile(task(before.getReference().get(Source.SERVER)), user.getUid(), "RESIDENT");
            assertRepoError(IncidentRepository.Error.PERMISSION_DENIED,
                    resident.repo.manager()::listAll);
        } finally {
            // Chi khoi phuc ten cua tai khoan demo; khong xoa profile/Auth hay doi quyen.
            task(before.getReference().update("displayName", originalName));
        }
        resident.authRepo.signOut();
        assertNull(authCall(resident.authRepo::getCurrentUser));
        assertRepoError(IncidentRepository.Error.AUTH_REQUIRED, resident.repo.resident()::listMine);
        authError(cb -> resident.authRepo.signIn(required("residentEmail"), UUID.randomUUID().toString(), cb));
        assertNull(authCall(resident.authRepo::getCurrentUser));
        login(resident, "RESIDENT");
    }

    @Test public void registrationCreatesResidentProfile() throws Exception {
        assumeTrue("NOT_RUN: signupEmail/signupPassword must name an approved unused test identity",
                config.containsKey("signupEmail") && config.containsKey("signupPassword"));
        Session signup = session("signup");
        User created = authCall(cb -> signup.authRepo.register("A06 Signup Smoke",
                required("signupEmail"), required("signupPassword"), cb));
        assertEquals("RESIDENT", created.getRole());
        assertProfile(task(signup.db.collection("users").document(created.getUid()).get(Source.SERVER)),
                created.getUid(), "RESIDENT");
        authError(cb -> signup.authRepo.register("Duplicate Signup", required("signupEmail"),
                required("signupPassword"), cb));
        assertEquals(created.getUid(), signup.auth.getCurrentUser().getUid());
        assertProfile(task(signup.db.collection("users").document(created.getUid()).get(Source.SERVER)),
                created.getUid(), "RESIDENT");
        signup.authRepo.signOut();
        assertNull(authCall(signup.authRepo::getCurrentUser));
        User signedIn = authCall(cb -> signup.authRepo.signIn(required("signupEmail"),
                required("signupPassword"), cb));
        assertEquals(created.getUid(), signedIn.getUid());
        // Giu tai khoan de owner doi chieu Auth + Firestore; khong tu xoa hay tai su dung email.
    }

    @Test public void incidentLifecycleWithTrustedManagerAndSecondResident() throws Exception {
        Session resident = session("resident");
        Session manager = session("manager");
        Session other = session("otherResident");
        User owner = login(resident, "RESIDENT");
        User trusted = login(manager, "MANAGER");
        User stranger = login(other, "RESIDENT");
        assertNotEquals(owner.getUid(), trusted.getUid());
        assertNotEquals(owner.getUid(), stranger.getUid());
        String runId = UUID.randomUUID().toString();
        NewIncidentInput draft = new NewIncidentInput("A07 smoke " + runId,
                "Authorized backend smoke test", "DEMO-ONLY", "URGENT");
        IncidentSnapshot created = repoCall(cb -> resident.repo.resident().create(draft, runId, cb));
        if (emulator) {
            // Repeat a committed submission as if its first readback had not reached the form.
            IncidentSnapshot retried = repoCall(cb -> resident.repo.resident().create(draft, runId, cb));
            IncidentSnapshot reconciled = repoCall(cb -> resident.repo.resident().reconcileCreate(runId, cb));
            assertEquals(created.getId(), retried.getId());
            assertEquals(created.getId(), reconciled.getId());
            assertEquals(created.getId(), FirebaseBackendSmokeTest.<IncidentSnapshot>repoCall(
                    cb -> manager.repo.manager().get(runId, cb)).getId());
            FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(
                    IncidentRepository.Error.PERMISSION_DENIED, cb -> other.repo.manager().get(runId, cb));
            assertEquals(1, FirebaseBackendSmokeTest.<List<IncidentHistorySnapshot>>repoCall(
                    cb -> resident.repo.resident().historyMine(runId, cb)).size());
            NewIncidentInput changed = new NewIncidentInput("Different", "Other", "DEMO-ONLY", "URGENT");
            FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.CONFLICT,
                    cb -> resident.repo.resident().create(changed, runId, cb));
        }
        assertEquals("NEW", created.getStatusCode());
        assertEquals(0, created.getRevision());
        assertEquals(owner.getUid(), created.getResidentId());
        assertEquals(4L * 60 * 60 * 1000, created.getDueAtMillis() - created.getCreatedAtMillis());
        assertTrue(contains(repoCall(resident.repo.resident()::listMine), created.getId()));
        assertTrue(contains(repoCall(manager.repo.manager()::listAll), created.getId()));
        assertFalse(contains(repoCall(other.repo.resident()::listMine), created.getId()));
        assertEquals(created.getId(), FirebaseBackendSmokeTest.<IncidentSnapshot>repoCall(
                cb -> resident.repo.resident().getMine(created.getId(), cb)).getId());
        FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.PERMISSION_DENIED,
                cb -> other.repo.resident().getMine(created.getId(), cb));
        FirebaseBackendSmokeTest.<List<IncidentHistorySnapshot>>assertRepoError(IncidentRepository.Error.PERMISSION_DENIED,
                cb -> other.repo.resident().historyMine(created.getId(), cb));
        // Probe Rules truc tiep, tranh chi chung minh role guard o Java.
        denied(other.db.collection("incidents").document(created.getId()).get(Source.SERVER));
        denied(resident.db.collection("incidents").orderBy("createdAt",
                com.google.firebase.firestore.Query.Direction.DESCENDING).limit(50).get(Source.SERVER));
        FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.PERMISSION_DENIED,
                cb -> manager.repo.manager().complete(created.getId(), expected(created), cb));
        CommandPrecondition assignRequest = expected(created);
        FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.VALIDATION,
                cb -> manager.repo.manager().assign(created.getId(), assignRequest, " ", cb));
        IncidentSnapshot assigned = repoCall(cb -> manager.repo.manager().assign(
                created.getId(), assignRequest, "A07 Demo Handler", cb));
        assertEquals("ASSIGNED", assigned.getStatusCode());
        assertEquals(1, assigned.getRevision());
        FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.CONFLICT,
                cb -> manager.repo.manager().assign(created.getId(), assignRequest, "A07 Demo Handler", cb));
        FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.CONFLICT,
                cb -> manager.repo.manager().start(created.getId(), expected(created), cb));
        IncidentSnapshot started = repoCall(cb -> manager.repo.manager().start(
                created.getId(), expected(assigned), cb));
        assertEquals("IN_PROGRESS", started.getStatusCode());
        IncidentSnapshot completed = repoCall(cb -> manager.repo.manager().complete(
                created.getId(), expected(started), cb));
        assertEquals("COMPLETED", completed.getStatusCode());
        FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.PERMISSION_DENIED,
                cb -> other.repo.resident().confirm(created.getId(), expected(completed), true, cb));
        IncidentSnapshot reopened = repoCall(cb -> resident.repo.resident().confirm(
                created.getId(), expected(completed), false, emulator ? "Local QA note" : null, cb));
        assertEquals("IN_PROGRESS", reopened.getStatusCode());
        assertEquals(created.getDueAtMillis(), reopened.getDueAtMillis());
        IncidentSnapshot completedAgain = repoCall(cb -> manager.repo.manager().complete(
                created.getId(), expected(reopened), cb));
        IncidentSnapshot closed = repoCall(cb -> resident.repo.resident().confirm(
                created.getId(), expected(completedAgain), true, cb));
        assertEquals("CLOSED", closed.getStatusCode());
        assertEquals(6, closed.getRevision());
        FirebaseBackendSmokeTest.<IncidentSnapshot>assertRepoError(IncidentRepository.Error.PERMISSION_DENIED,
                cb -> resident.repo.resident().confirm(created.getId(), expected(closed), true, cb));
        List<IncidentHistorySnapshot> history = repoCall(
                cb -> resident.repo.resident().historyMine(created.getId(), cb));
        String[] actions = {"CREATE", "ASSIGN", "START_WORK", "MARK_COMPLETE",
                "REPORT_UNRESOLVED", "MARK_COMPLETE", "CONFIRM_RESOLVED"};
        String[] states = {"NEW", "ASSIGNED", "IN_PROGRESS", "COMPLETED",
                "IN_PROGRESS", "COMPLETED", "CLOSED"};
        assertEquals(actions.length, history.size());
        assertEquals(emulator ? "Local QA note" : null, history.get(4).getNote());
        for (int i = 0; i < history.size(); i++) {
            IncidentHistorySnapshot event = history.get(i);
            assertEquals(i, event.getRevision());
            assertEquals(actions[i], event.getAction().name());
            assertEquals(states[i], event.getToStatus().name());
            assertEquals(i == 0 || i == 4 || i == 6 ? owner.getUid() : trusted.getUid(), event.getActorId());
            if (i == 0) assertNull(event.getFromStatus());
            else {
                assertEquals(states[i - 1], event.getFromStatus().name());
                assertTrue(event.getOccurredAtMillis() >= history.get(i - 1).getOccurredAtMillis());
            }
        }
        assertEquals(closed.getLastEventId(), history.get(6).getEventId());
        assertEquals(closed.getUpdatedAtMillis(), history.get(6).getOccurredAtMillis());
        assertEquals(created.getCreatedAtMillis(), history.get(0).getOccurredAtMillis());
        // Emit only synthetic incident ID for owner audit; credentials and UID are never logged.
        android.util.Log.i("BackendSmoke", "A07 verified incident=" + created.getId() + " history=7");
    }

    private Session session(String identity) {
        FirebaseOptions options;
        if (emulator) {
            options = new FirebaseOptions.Builder().setProjectId(DEMO_PROJECT)
                    .setApplicationId("1:1234567890:android:1234567890abcdef123456")
                    .setApiKey("demo-emulator-key").build();
        } else {
            options = FirebaseOptions.fromResource(context);
            assertNotNull("BLOCKED: real Android google-services.json required", options);
            assertEquals("Refuse another Firebase project", LIVE_PROJECT, options.getProjectId());
        }
        FirebaseApp app = FirebaseApp.initializeApp(context, options, "smoke-" + UUID.randomUUID());
        Session session = new Session(app, identity);
        sessions.add(session);
        session.db.setFirestoreSettings(new FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(false).build());
        if (emulator) {
            String host = config.getProperty("emulatorHost", "localhost");
            assertTrue("Only local Android emulator/adb reverse hosts allowed",
                    host.equals("10.0.2.2") || host.equals("127.0.0.1") || host.equals("localhost"));
            assertTrue("BLOCKED: emulator HTTP disallowed; use localhost + adb reverse on API37. "
                    + "Do not weaken the production Manifest for a smoke test.",
                    NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host));
            session.auth.useEmulator(host, 9099);
            session.db.useEmulator(host, 8087);
        }
        return session;
    }

    private User login(Session session, String role) throws Exception {
        User user = authCall(cb -> session.authRepo.signIn(required(session.identity + "Email"),
                required(session.identity + "Password"), cb));
        assertEquals("BLOCKED: expected trusted role not present; no promotion is attempted", role, user.getRole());
        assertProfile(task(session.db.collection("users").document(user.getUid()).get(Source.SERVER)),
                user.getUid(), role);
        return user;
    }

    private String required(String key) {
        String value = config.getProperty(key);
        assertTrue("BLOCKED: missing private fixture property " + key, value != null && !value.isEmpty());
        return value;
    }

    private static void assertProfile(DocumentSnapshot profile, String uid, String role) {
        assertTrue(profile.exists());
        assertNotNull(profile.getData());
        assertEquals(5, profile.getData().size());
        assertEquals(uid, profile.getString("uid"));
        assertEquals(role, profile.getString("role"));
        assertNotNull(profile.getString("displayName"));
        assertNotNull(profile.getString("email"));
        assertNotNull(profile.getTimestamp("createdAt"));
    }

    private static boolean contains(List<IncidentSnapshot> items, String id) {
        for (IncidentSnapshot item : items) if (id.equals(item.getId())) return true;
        return false;
    }

    private static CommandPrecondition expected(IncidentSnapshot incident) {
        return new CommandPrecondition(incident.getStatusCode(), incident.getRevision(), UUID.randomUUID().toString());
    }

    private static <T> T task(Task<T> task) throws Exception {
        return Tasks.await(task, 45, TimeUnit.SECONDS);
    }

    private static void denied(Task<?> task) throws Exception {
        try { task(task); fail("Expected server PERMISSION_DENIED"); }
        catch (ExecutionException rejected) {
            assertTrue(rejected.getCause() instanceof FirebaseFirestoreException);
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    ((FirebaseFirestoreException) rejected.getCause()).getCode());
        }
    }

    private static <T> T repoCall(Consumer<IncidentRepository.Callback<T>> operation) throws Exception {
        Result<T> result = invoke(operation);
        assertNull("Unexpected repository error: " + result.error, result.error);
        return result.value;
    }

    private static <T> void assertRepoError(IncidentRepository.Error expected,
                                            Consumer<IncidentRepository.Callback<T>> operation) throws Exception {
        assertEquals(expected, invoke(operation).error);
    }

    private static <T> Result<T> invoke(Consumer<IncidentRepository.Callback<T>> operation) throws Exception {
        Result<T> result = new Result<>();
        CountDownLatch done = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<Boolean> onMain = new AtomicReference<>(false);
        operation.accept(new IncidentRepository.Callback<T>() {
            @Override public void onSuccess(T value) { result.value = value; finish(); }
            @Override public void onError(IncidentRepository.Error error) { result.error = error; finish(); }
            private void finish() {
                calls.incrementAndGet();
                onMain.set(Looper.myLooper() == Looper.getMainLooper());
                done.countDown();
            }
        });
        assertTrue("Repository callback timeout", done.await(60, TimeUnit.SECONDS));
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        assertEquals("Duplicate callback", 1, calls.get());
        assertTrue("Repository callback must run on main thread", onMain.get());
        return result;
    }

    private static User authCall(Consumer<AuthRepository.Callback<User>> operation) throws Exception {
        AtomicReference<User> value = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        operation.accept(new AuthRepository.Callback<User>() {
            @Override public void onSuccess(User user) { value.set(user); done.countDown(); }
            @Override public void onError(String message) { error.set(message); done.countDown(); }
        });
        assertTrue("Auth callback timeout", done.await(60, TimeUnit.SECONDS));
        assertTrue("Auth smoke failed; inspect provider/profile without publishing credentials", error.get() == null);
        return value.get();
    }

    private static void authError(Consumer<AuthRepository.Callback<User>> operation) throws Exception {
        AtomicReference<Boolean> rejected = new AtomicReference<>(false);
        CountDownLatch done = new CountDownLatch(1);
        operation.accept(new AuthRepository.Callback<User>() {
            @Override public void onSuccess(User user) { done.countDown(); }
            @Override public void onError(String message) { rejected.set(true); done.countDown(); }
        });
        assertTrue("Auth error callback timeout", done.await(60, TimeUnit.SECONDS));
        assertTrue("Expected Auth error without account/profile mutation", rejected.get());
    }

    private static final class Result<T> {
        T value;
        IncidentRepository.Error error;
    }

    private static final class Session {
        final FirebaseApp app;
        final FirebaseAuth auth;
        final FirebaseFirestore db;
        final FirebaseAuthRepository authRepo;
        final FirebaseIncidentRepository repo;
        final String identity;
        Session(FirebaseApp app, String identity) {
            this.app = app;
            this.identity = identity;
            auth = FirebaseAuth.getInstance(app);
            db = FirebaseFirestore.getInstance(app);
            authRepo = new FirebaseAuthRepository(auth, db);
            repo = new FirebaseIncidentRepository(auth, db);
        }
    }
}
