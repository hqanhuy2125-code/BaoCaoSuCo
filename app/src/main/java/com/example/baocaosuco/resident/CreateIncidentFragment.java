package com.example.baocaosuco.resident;

import android.os.Bundle;
import android.net.Uri;
import android.util.AtomicFile;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.Toast;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.baocaosuco.R;
import com.example.baocaosuco.resident.photo.EvidenceUiText;
import com.example.baocaosuco.resident.photo.SupabaseEvidenceClient;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.example.baocaosuco.data.incident.IncidentHistorySnapshot;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.resident.photo.IncidentPhotoController;
import com.example.baocaosuco.resident.photo.IncidentPhotoProcessor;
import com.example.baocaosuco.resident.photo.IncidentPhotoUiBridge;
import com.example.baocaosuco.resident.photo.IncidentPhotoViewBinder;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.example.baocaosuco.resident.photo.PendingReportedPhoto;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.json.JSONException;
import org.json.JSONObject;
import com.example.baocaosuco.integration.ui.IncidentUiText;

public class CreateIncidentFragment extends Fragment implements ResidentIncidentCoordinator.View, IncidentPhotoViewBinder.ErrorHandler {

    private TextInputEditText etTitle, etLocation, etDesc;
    private RadioGroup rgPriority;
    private View formRoot;
    private MaterialButton btnSubmit;
    private ProgressBar pbLoading;
    private MaterialCardView cvPhotoPreview;
    private ImageView ivCapturedPhoto;
    private View btnRemovePhoto;

    private ResidentIncidentCoordinator coordinator;
    private IncidentPhotoUiBridge photoBridge;
    private IncidentPhotoViewBinder photoViewBinder;
    private boolean submitting;
    private boolean uploading;
    private String savedIncident;
    private String draftOwner;
    private String submission;
    private NewIncidentInput submittedInput;
    private boolean draftUnreadable;
    private AtomicFile draftFile;
    private PendingReportedPhoto pendingPhoto;
    private MaterialButton discardPending;
    private SupabaseEvidenceClient evidence;
    private FirebaseAuth.AuthStateListener authListener;
    private TextView message;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_create_incident, container, false);
        formRoot = view;

        etTitle = view.findViewById(R.id.et_incident_title);
        etLocation = view.findViewById(R.id.et_incident_location);
        etDesc = view.findViewById(R.id.et_incident_desc);
        rgPriority = view.findViewById(R.id.rg_priority);
        btnSubmit = view.findViewById(R.id.btn_submit_incident);
        bindPriorityCards(view);
        com.example.baocaosuco.integration.ui.UiMotion.press(btnSubmit, true);
        clearErrorOnEdit(R.id.til_incident_title, etTitle);
        clearErrorOnEdit(R.id.til_incident_location, etLocation);
        clearErrorOnEdit(R.id.til_incident_desc, etDesc);
        pbLoading = view.findViewById(R.id.pb_submit_loading);
        cvPhotoPreview = view.findViewById(R.id.cv_photo_preview);
        ivCapturedPhoto = view.findViewById(R.id.iv_captured_photo);
        btnRemovePhoto = view.findViewById(R.id.btn_remove_photo);

        savedIncident = null;
        pendingPhoto = null;
        submission = null;
        submittedInput = null;
        draftUnreadable = false;
        draftFile = null;
        draftOwner = savedInstanceState == null ? currentUid()
                : savedInstanceState.getString("evidence_draft_owner", currentUid());
        authListener = auth -> {
            if (draftOwner != null && !draftOwner.equals(currentUid())) {
                if (evidence != null) evidence.close();
                uploading = false;
                photoBridge.clearSelected();
                showMessage(savedIncident == null ? "Phiên đăng nhập đã thay đổi."
                        : "Phiên đăng nhập đã thay đổi. Báo cáo đã lưu.");
                renderBusy();
            }
        };
        coordinator = new ResidentIncidentCoordinator(new FirebaseIncidentRepository().resident(), this);
        if (draftOwner != null && draftOwner.equals(currentUid())) {
            File privateDir = requireContext().getNoBackupFilesDir();
            draftFile = new AtomicFile(new File(privateDir, "resident-submit-" + android.net.Uri.encode(draftOwner)));
            restoreSubmission();
        }

        LinearLayout formContainer = (LinearLayout) ((ViewGroup) cvPhotoPreview.getParent());
        int index = formContainer.indexOfChild(cvPhotoPreview);

        MaterialButton btnCaptureDynamic = new MaterialButton(requireContext());
        btnCaptureDynamic.setId(R.id.photo_capture);
        btnCaptureDynamic.setText("Chụp ảnh");
        formContainer.addView(btnCaptureDynamic, index);

        MaterialButton btnGalleryDynamic = new MaterialButton(requireContext());
        btnGalleryDynamic.setId(R.id.photo_gallery);
        btnGalleryDynamic.setText("Chọn ảnh từ thư viện");
        formContainer.addView(btnGalleryDynamic, index + 1);

        for (MaterialButton button : new MaterialButton[]{btnCaptureDynamic, btnGalleryDynamic}) {
            button.setBackgroundTintList(androidx.appcompat.content.res.AppCompatResources.getColorStateList(
                    button.getContext(), R.color.f7_photo_button_bg));
            button.setTextColor(androidx.appcompat.content.res.AppCompatResources.getColorStateList(
                    button.getContext(), R.color.f7_photo_button_fg));
        }

        // Hướng D: both photo buttons are pills with a bold black outline.
        float photoDensity = getResources().getDisplayMetrics().density;
        for (MaterialButton button : new MaterialButton[]{btnCaptureDynamic, btnGalleryDynamic}) {
            button.setStrokeWidth(Math.round(3 * photoDensity));
            button.setStrokeColor(androidx.core.content.ContextCompat.getColorStateList(
                    requireContext(), R.color.d_outline));
            button.setCornerRadius(Math.round(getResources().getDimension(R.dimen.d_radius_pill)));
            button.setAllCaps(false);
        }
        // The gallery button is the secondary action: outlined, same colour family.
        btnGalleryDynamic.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        btnGalleryDynamic.setStrokeColor(androidx.core.content.ContextCompat.getColorStateList(
                requireContext(), R.color.d_outline));
        btnGalleryDynamic.setStrokeWidth(Math.round(3 * getResources().getDisplayMetrics().density));
        btnGalleryDynamic.setBackgroundTintList(androidx.core.content.ContextCompat.getColorStateList(
                requireContext(), R.color.d_surface));
        btnGalleryDynamic.setTextColor(androidx.core.content.ContextCompat.getColor(
                requireContext(), R.color.d_ink));

        message = new TextView(requireContext());
        message.setId(R.id.incident_form_message);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        formContainer.addView(message, index + 2);
        discardPending = new MaterialButton(requireContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        discardPending.setText("Bỏ ảnh chờ gửi");
        // Hướng D look for the button main added: bold black outline, ink text, pill.
        discardPending.setStrokeWidth(Math.round(3 * getResources().getDisplayMetrics().density));
        discardPending.setStrokeColor(androidx.core.content.ContextCompat.getColorStateList(
                requireContext(), R.color.d_outline));
        discardPending.setTextColor(androidx.core.content.ContextCompat.getColor(
                requireContext(), R.color.d_ink));
        discardPending.setCornerRadius(Math.round(getResources().getDimension(R.dimen.d_radius_pill)));
        discardPending.setVisibility(View.GONE);
        discardPending.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setMessage("Bỏ ảnh đang chờ gửi trên thiết bị? Báo cáo đã lưu vẫn được giữ.")
                .setNegativeButton("Giữ ảnh", null)
                .setPositiveButton("Bỏ ảnh", (dialog, which) -> {
                    if (draftOwner.equals(currentUid()) && !uploading && savedIncident != null) {
                        finishSubmission("Đã lưu báo cáo. Đã bỏ ảnh chờ gửi trên thiết bị.");
                    }
                }).show());
        formContainer.addView(discardPending, index + 3);
        showMessage("Ảnh xem trước được giữ trên thiết bị.");
        ResidentMainActivity host = (ResidentMainActivity) requireActivity();
        photoBridge = host.photoBridge();
        host.setPhotoListener(new IncidentPhotoUiBridge.Listener() {
            @Override public void onBusy(boolean busy) {
                photoViewBinder.onBusy(busy);
                renderBusy();
            }
            @Override public void onPhotoReady(IncidentPhotoProcessor.PreparedPhoto photo) {
                cvPhotoPreview.setVisibility(View.VISIBLE);
                photoViewBinder.onPhotoReady(photo);
                if (savedIncident == null) showMessage("Ảnh xem trước được giữ trên thiết bị.");
            }
            @Override public void onPhotoCleared() {
                cvPhotoPreview.setVisibility(View.GONE);
                photoViewBinder.onPhotoCleared();
                if (savedIncident == null) showMessage("Ảnh xem trước được giữ trên thiết bị.");
            }
            @Override public void onCancelled(IncidentPhotoController.Source source) {
                if (photoViewBinder != null) photoViewBinder.onCancelled(source);
            }
            @Override public void onPickerError(IncidentPhotoController.Source source, IncidentPhotoController.Error error) {
                CreateIncidentFragment.this.onPickerError(source, error);
            }
            @Override public void onProcessingError(IncidentPhotoProcessor.Failure error) {
                CreateIncidentFragment.this.onProcessingError(error);
            }
        });

        photoViewBinder = new IncidentPhotoViewBinder(
                btnCaptureDynamic, btnGalleryDynamic, btnRemovePhoto, ivCapturedPhoto, null, this
        );
        photoViewBinder.attach(photoBridge);
        cvPhotoPreview.setVisibility(photoBridge.currentPhoto() == null ? View.GONE : View.VISIBLE);
        if (rgPriority.getCheckedRadioButtonId() == View.NO_ID) rgPriority.check(R.id.rb_priority_normal);
        refreshPhotoAccess();

        if (savedIncident != null) {
            showMessage("Báo cáo đã lưu. Ảnh đang chờ gửi trên thiết bị.");
        } else if (draftUnreadable) {
            showMessage("Không thể đọc báo cáo đang chờ trên thiết bị. Hãy mở lại màn hình để thử lại.");
        } else if (submission != null) {
            showMessage("Có báo cáo chưa xác nhận. Nhấn gửi lại để tiếp tục cùng báo cáo.");
        }
        btnSubmit.setOnClickListener(v -> {
            if (savedIncident != null) uploadEvidence();
            else submitIncident();
        });
        FirebaseAuth.getInstance().addAuthStateListener(authListener);

        return view;
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle state) {
        super.onViewStateRestored(state);
        if (submittedInput == null || !draftOwner.equals(currentUid())) return;
        etTitle.setText(submittedInput.getTitle());
        etLocation.setText(submittedInput.getLocation());
        etDesc.setText(submittedInput.getDescription());
        int priority = R.id.rb_priority_normal;
        if ("URGENT".equals(submittedInput.getPriority())) priority = R.id.rb_priority_urgent;
        else if ("LOW".equals(submittedInput.getPriority())) priority = R.id.rb_priority_low;
        rgPriority.check(priority);
    }

    private void submitIncident() {
        if (savedIncident != null || submitting || photoBridge.isBusy() || !btnSubmit.isEnabled()) return;
        if (draftFile == null || draftUnreadable || !draftOwner.equals(currentUid())) return;
        if (submittedInput != null) {
            coordinator.submit(submittedInput, submission);
            return;
        }
        String title = etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
        String location = etLocation.getText() != null ? etLocation.getText().toString().trim() : "";
        String desc = etDesc.getText() != null ? etDesc.getText().toString().trim() : "";
        String priority = "NORMAL";
        int checkedId = rgPriority.getCheckedRadioButtonId();
        if (checkedId == R.id.rb_priority_urgent) {
            priority = "URGENT";
        } else if (checkedId == R.id.rb_priority_low) {
            priority = "LOW";
        }

        final NewIncidentInput input;
        try {
            input = new NewIncidentInput(title, desc, location, priority);
        } catch (IllegalArgumentException invalid) {
            showFieldErrors(title, desc, location);
            onError(IncidentRepository.Error.VALIDATION);
            return;
        }
        String id = UUID.randomUUID().toString();
        Uri uri = photoBridge.currentUri();
        PendingReportedPhoto picked = null;
        if (uri != null) {
            picked = new PendingReportedPhoto(requireContext(), draftOwner, id);
            try {
                picked.stage(requireContext(), uri);
            } catch (IOException failure) {
                showMessage("Không thể giữ ảnh để gửi. Hãy chọn lại ảnh và thử lại.");
                return;
            }
        }
        if (!persistSubmission(id, input, picked != null, false)) {
            showMessage("Không thể lưu báo cáo đang chờ trên thiết bị. Hãy thử lại.");
            return;
        }
        pendingPhoto = picked;
        submission = id;
        submittedInput = input;
        coordinator.submit(input, id);
    }

    /** Name in bold and the allowed time under it; the hours come from the SLA table. */
    private void bindPriorityCards(View view) {
        int[][] cards = {{R.id.rb_priority_urgent, R.string.stats_priority_urgent},
                {R.id.rb_priority_normal, R.string.stats_priority_normal},
                {R.id.rb_priority_low, R.string.stats_priority_low}};
        String[] codes = {"URGENT", "NORMAL", "LOW"};
        for (int i = 0; i < cards.length; i++) {
            android.widget.TextView card = view.findViewById(cards[i][0]);
            String name = getString(cards[i][1]);
            String sub = getString(R.string.form_priority_sla, com.example.baocaosuco.integration.ui.SlaHours.forPriority(codes[i]));
            android.text.SpannableString text = new android.text.SpannableString(name + "\n" + sub);
            text.setSpan(new android.text.style.RelativeSizeSpan(0.86f), name.length() + 1,
                    text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.NORMAL),
                    name.length() + 1, text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            card.setText(text);
        }
    }

    private void clearErrorOnEdit(int layoutId, TextInputEditText edit) {
        com.google.android.material.textfield.TextInputLayout layout = requireViewOrNull(layoutId);
        if (layout == null) return;
        edit.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { layout.setError(null); }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
    }

    private com.google.android.material.textfield.TextInputLayout requireViewOrNull(int id) {
        View root = formRoot != null ? formRoot : getView();
        View found = root == null ? null : root.findViewById(id);
        return found instanceof com.google.android.material.textfield.TextInputLayout
                ? (com.google.android.material.textfield.TextInputLayout) found : null;
    }

    /**
     * Shows the existing validation message on the field(s) the contract rejects. Each field is
     * checked by asking {@link NewIncidentInput} itself with the other fields known to be valid,
     * so the rules are not repeated here.
     */
    private void showFieldErrors(String title, String desc, String location) {
        String message = com.example.baocaosuco.integration.ui.IncidentUiText.error(
                IncidentRepository.Error.VALIDATION);
        if (rejected(title, "d", "l")) setFieldError(R.id.til_incident_title, message);
        if (rejected("t", "d", location)) setFieldError(R.id.til_incident_location, message);
        if (rejected("t", desc, "l")) setFieldError(R.id.til_incident_desc, message);
    }

    private boolean rejected(String title, String desc, String location) {
        try {
            new NewIncidentInput(title, desc, location, "NORMAL");
            return false;
        } catch (IllegalArgumentException invalid) {
            return true;
        }
    }

    private void setFieldError(int layoutId, String message) {
        com.google.android.material.textfield.TextInputLayout layout = requireViewOrNull(layoutId);
        if (layout != null) layout.setError(message);
    }

    private void restoreSubmission() {
        try {
            JSONObject draft = new JSONObject(new String(draftFile.readFully(), StandardCharsets.UTF_8));
            String id = UUID.fromString(draft.getString("id")).toString();
            NewIncidentInput input = new NewIncidentInput(draft.getString("title"), draft.getString("description"),
                    draft.getString("location"), draft.getString("priority"));
            submission = id;
            submittedInput = input;
            if (draft.optBoolean("pendingPhoto")) {
                pendingPhoto = new PendingReportedPhoto(requireContext(), draftOwner, id);
                if (draft.optBoolean("reportSaved")) savedIncident = id;
            }
        } catch (FileNotFoundException absent) {
            draftUnreadable = draftFile.getBaseFile().exists();
        } catch (IOException | JSONException | IllegalArgumentException invalid) {
            draftUnreadable = true;
        }
    }

    private boolean persistSubmission(String id, NewIncidentInput input, boolean hasPhoto, boolean reportSaved) {
        FileOutputStream stream = null;
        try {
            JSONObject draft = new JSONObject().put("id", id).put("title", input.getTitle())
                    .put("description", input.getDescription()).put("location", input.getLocation())
                    .put("priority", input.getPriority()).put("pendingPhoto", hasPhoto)
                    .put("reportSaved", reportSaved);
            byte[] expected = draft.toString().getBytes(StandardCharsets.UTF_8);
            stream = draftFile.startWrite();
            stream.write(expected);
            draftFile.finishWrite(stream);
            stream = null;
            return Arrays.equals(expected, draftFile.readFully());
        } catch (IOException | JSONException failure) {
            if (stream != null) draftFile.failWrite(stream);
            return false;
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("evidence_draft_owner", draftOwner);
    }

    @Override
    public void onDestroyView() {
        FirebaseAuth.getInstance().removeAuthStateListener(authListener);
        if (evidence != null) evidence.close();
        evidence = null;
        uploading = false;
        super.onDestroyView();
        if (coordinator != null) coordinator.close();
        ((ResidentMainActivity) requireActivity()).setPhotoListener(null);
        photoViewBinder = null;
        photoBridge = null;
    }

    @Override
    public void onBusy(boolean busy) {
        submitting = busy;
        if (busy) showMessage("Đang gửi báo cáo…");
        renderBusy();
    }

    boolean isSubmitting() { return submitting || uploading; }

    void refreshPhotoAccess() {
        if (photoViewBinder != null) renderBusy();
    }

    private void renderBusy() {
        boolean busy = submitting || uploading || photoBridge.isBusy();
        boolean verified = ((ResidentMainActivity) requireActivity()).isResidentVerified()
                && draftOwner != null && draftOwner.equals(currentUid());
        boolean persisted = savedIncident != null;
        boolean editable = verified && !busy && !persisted && submission == null && !draftUnreadable;
        photoViewBinder.setResidentVerified(editable);
        etTitle.setEnabled(editable);
        etLocation.setEnabled(editable);
        etDesc.setEnabled(editable);
        for (int i = 0; i < rgPriority.getChildCount(); i++) {
            rgPriority.getChildAt(i).setEnabled(editable);
        }
        pbLoading.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (persisted) btnSubmit.setText(uploading ? "Đang gửi ảnh…" : "Thử gửi lại ảnh");
        else if (submission != null) btnSubmit.setText("Thử gửi lại báo cáo");
        btnSubmit.setEnabled(verified && !busy && !draftUnreadable && (!persisted || pendingPhoto != null));
        discardPending.setVisibility(verified && persisted && pendingPhoto != null && !busy ? View.VISIBLE : View.GONE);
    }

    private void showMessage(String text) { message.setText(text); }

    @Override
    public void onList(List<IncidentSnapshot> incidents) {}

    @Override
    public void onDetail(IncidentSnapshot incident, List<IncidentHistorySnapshot> history) {}

    @Override
    public void onSaved(IncidentSnapshot incident) {
        if (submission == null || !submission.equals(incident.getId())
                || !draftOwner.equals(incident.getResidentId()) || !draftOwner.equals(currentUid())) return;
        savedIncident = incident.getId();
        if (pendingPhoto == null) {
            finishSubmission("Đã lưu báo cáo.");
            return;
        }
        // A failure to record this hint still leaves the original attempt available for reconciliation.
        persistSubmission(submission, submittedInput, true, true);
        uploadEvidence();
    }

    private void finishSubmission(String result) {
        draftFile.delete();
        if (pendingPhoto != null) pendingPhoto.delete();
        submission = null;
        submittedInput = null;
        pendingPhoto = null;
        Toast.makeText(requireContext(), result, Toast.LENGTH_LONG).show();
        ((ResidentMainActivity) requireActivity()).switchToHome();
    }

    private String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    private void uploadEvidence() {
        if (uploading || savedIncident == null || pendingPhoto == null || !draftOwner.equals(currentUid())) return;
        if (evidence == null) evidence = new SupabaseEvidenceClient(requireContext());
        uploading = true;
        showMessage("Báo cáo đã lưu. Đang gửi ảnh…");
        renderBusy();
        evidence.uploadPendingReported(pendingPhoto,
                new SupabaseEvidenceClient.Callback<SupabaseEvidenceClient.Evidence>() {
            @Override public void onSuccess(SupabaseEvidenceClient.Evidence data) {
                uploading = false;
                finishSubmission("Đã lưu báo cáo và ảnh.");
            }

            @Override public void onError(SupabaseEvidenceClient.Error error) {
                uploading = false;
                showMessage("Báo cáo đã lưu. Chưa xác nhận ảnh. " + EvidenceUiText.error(error)
                        + " Ảnh chờ được giữ trên thiết bị. Mở lại mục Báo sự cố để gửi lại.");
                renderBusy();
            }
        });
    }

    @Override
    public void onError(IncidentRepository.Error error) {
        showMessage(IncidentUiText.error(error)
                + (submission == null ? "" : " Báo cáo chưa được xác nhận. Hãy thử lại với cùng nội dung."));
    }

    @Override
    public void onPickerError(IncidentPhotoController.Source source, IncidentPhotoController.Error error) {
        showMessage("Không thể mở hoặc nhận ảnh. Vui lòng thử lại.");
    }

    @Override
    public void onProcessingError(IncidentPhotoProcessor.Failure error) {
        showMessage("Ảnh không hợp lệ hoặc không đọc được. Hãy chọn ảnh khác.");
    }
}
