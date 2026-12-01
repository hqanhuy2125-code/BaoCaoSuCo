package com.example.baocaosuco.resident;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.baocaosuco.R;
import com.example.baocaosuco.integration.ui.DTag;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.IncidentListUi;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import com.example.baocaosuco.logic.IncidentStatus;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * "Cần bạn xác nhận": the resident's own Hoàn tất incidents, longest waiting first. It only lists
 * and opens the existing {@link ResidentDetailActivity}, where Đồng ý / Chưa xong already live;
 * it adds no write path. Other notifications reflect the latest status of each loaded incident.
 */
public class ResidentPendingFragment extends Fragment {
    private IncidentListUi.PageLoader pages;
    private String pageOwner;
    private final FirebaseAuth.AuthStateListener authListener = auth -> {
        if (isResumed() && !samePageOwner()) restartForCurrentUser();
    };
    private View progress;
    private View skeleton;
    private TextView status;
    private TextView state;
    private View retry;
    private View more;
    private LinearLayout list;
    private View empty;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_resident_pending, container, false);
        progress = view.findViewById(R.id.pending_progress);
        skeleton = view.findViewById(R.id.pending_skeleton);
        status = view.findViewById(R.id.tv_pending_status);
        state = view.findViewById(R.id.tv_pending_state);
        retry = view.findViewById(R.id.btn_pending_retry);
        more = view.findViewById(R.id.btn_pending_more);
        list = view.findViewById(R.id.pending_list_container);
        empty = view.findViewById(R.id.pending_empty);

        pages = new IncidentListUi.PageLoader(new FirebaseIncidentRepository().residentPages(),
                new IncidentListUi.PageLoader.Listener() {
                    @Override public void onPage(List<IncidentSnapshot> rows, boolean hasMore,
                                                 boolean loading) {
                        if (samePageOwner()) showPage(rows, hasMore, loading);
                    }

                    @Override public void onError(List<IncidentSnapshot> rows,
                                                  IncidentRepository.Error error) {
                        if (samePageOwner()) showError(rows, error);
                    }
                });
        view.findViewById(R.id.btn_pending_refresh).setOnClickListener(v -> restartForCurrentUser());
        retry.setOnClickListener(v -> continueLoading());
        more.setOnClickListener(v -> continueLoading());
        view.findViewById(R.id.btn_pending_go_home).setOnClickListener(v -> {
            if (getActivity() instanceof ResidentMainActivity) {
                ((ResidentMainActivity) getActivity()).switchToHome();
            }
        });
        showLoadingOnly();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Back from the detail screen reloads, so a just-confirmed incident disappears.
        restartForCurrentUser();
        FirebaseAuth.getInstance().addAuthStateListener(authListener);
    }

    @Override
    public void onPause() {
        FirebaseAuth.getInstance().removeAuthStateListener(authListener);
        pages.clear();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        pages.clear();
        pages = null;
        super.onDestroyView();
    }

    private void showLoadingOnly() {
        list.removeAllViews();
        empty.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        skeleton.setVisibility(View.VISIBLE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        status.setText(R.string.stats_loading);
    }

    private String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    private boolean samePageOwner() {
        return Objects.equals(pageOwner, currentUid());
    }

    private void restartForCurrentUser() {
        String uid = currentUid();
        if (!Objects.equals(pageOwner, uid)) {
            pageOwner = uid;
            publishPendingCount(0);
        }
        if (pageOwner == null) {
            pages.clear();
            showError(Collections.emptyList(), IncidentRepository.Error.AUTH_REQUIRED);
        } else {
            pages.restart();
        }
    }

    private void continueLoading() {
        if (pageOwner == null || !samePageOwner()) restartForCurrentUser();
        else pages.openMoreOrStop();
    }

    private void showPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty() && loading) { showLoadingOnly(); return; }
        skeleton.setVisibility(View.GONE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        more.setVisibility(!loading && hasMore ? View.VISIBLE : View.GONE);
        List<IncidentSnapshot> visibleRows = PendingConfirmations.notificationRows(rows, pageOwner);
        int pending = bind(visibleRows, !hasMore && !loading);
        showStatus(pageStatus(hasMore, loading, false), visibleRows.size(), pending);
    }

    private void showError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
        skeleton.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        retry.setVisibility(View.VISIBLE);
        state.setText(getString(R.string.stats_error) + "\n" + IncidentUiText.error(error));
        state.setVisibility(View.VISIBLE);
        List<IncidentSnapshot> visibleRows = PendingConfirmations.notificationRows(rows, pageOwner);
        int pending = bind(visibleRows, false);
        if (visibleRows.isEmpty()) status.setText("");
        else showStatus(pageStatus(true, false, true), visibleRows.size(), pending);
    }

    static int pageStatus(boolean hasMore, boolean loading, boolean partialError) {
        if (partialError) return R.string.stats_loaded_partial;
        if (loading) return R.string.stats_loading_more;
        return hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note;
    }

    private void showStatus(int pageMessage, int loaded, int pending) {
        status.setText(getString(pageMessage, loaded) + "\n"
                + getString(R.string.d_notif_pending_loaded, pending));
    }

    private void publishPendingCount(int pending) {
        PendingCountStore.shared().update(pageOwner, pending);
        if (getActivity() instanceof ResidentMainActivity) {
            ((ResidentMainActivity) getActivity()).refreshPendingBadge();
        }
    }

    private int bind(List<IncidentSnapshot> shown, boolean exhausted) {
        list.removeAllViews();
        empty.setVisibility(shown.isEmpty() && exhausted ? View.VISIBLE : View.GONE);
        int pending = 0;
        long now = System.currentTimeMillis();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (IncidentSnapshot incident : shown) {
            View row = inflater.inflate(R.layout.item_notification, list, false);
            boolean needsConfirmation = incident.getStatus() == IncidentStatus.COMPLETED;
            if (needsConfirmation) pending++;
            bindNotification(row, incident, needsConfirmation, now);
            row.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), ResidentDetailActivity.class);
                intent.putExtra("incident_id", incident.getId());
                startActivity(intent);
            });
            list.addView(row);
        }
        publishPendingCount(pending);
        return pending;
    }

    private void bindNotification(View row, IncidentSnapshot incident, boolean needsConfirmation, long now) {
        String title = incident.getTitle() == null ? "" : incident.getTitle();
        String handler = incident.getAssignedTo() == null ? "" : incident.getAssignedTo().trim();
        int titleRes;
        String text;
        int icon;
        DTag.Tone tone;
        switch (incident.getStatus()) {
            case COMPLETED:
                titleRes = R.string.d_notif_confirm_title; text = getString(R.string.d_notif_confirm_text, title);
                icon = R.drawable.ic_check_circle; tone = DTag.Tone.OK; break;
            case ASSIGNED:
                titleRes = R.string.d_notif_assigned_title;
                text = handler.isEmpty() ? getString(R.string.d_notif_assigned_text, title)
                        : getString(R.string.d_notif_assigned_by_text, title, handler);
                icon = R.drawable.ic_person; tone = DTag.Tone.INFO; break;
            case IN_PROGRESS:
                titleRes = R.string.d_notif_progress_title;
                text = handler.isEmpty() ? getString(R.string.d_notif_progress_text, title)
                        : getString(R.string.d_notif_progress_by_text, title, handler);
                icon = R.drawable.ic_wrench; tone = DTag.Tone.WARN; break;
            case CLOSED:
                titleRes = R.string.d_notif_closed_title; text = getString(R.string.d_notif_closed_text, title);
                icon = R.drawable.ic_check_circle; tone = DTag.Tone.OK; break;
            default:
                titleRes = R.string.d_notif_sent_title; text = getString(R.string.d_notif_sent_text, title);
                icon = R.drawable.ic_incident; tone = DTag.Tone.INFO;
        }
        ((TextView) row.findViewById(R.id.tv_notification_title)).setText(titleRes);
        ((TextView) row.findViewById(R.id.tv_notification_text)).setText(text);
        ((TextView) row.findViewById(R.id.tv_notification_time)).setText(needsConfirmation
                ? agoText(incident, now)
                : android.text.format.DateUtils.getRelativeTimeSpanString(incident.getUpdatedAtMillis(),
                        now, android.text.format.DateUtils.MINUTE_IN_MILLIS));
        DTag.circle((android.widget.ImageView) row.findViewById(R.id.iv_notification_icon), icon, tone);
        row.findViewById(R.id.dot_notification_unread).setVisibility(needsConfirmation ? View.VISIBLE : View.GONE);
        if (needsConfirmation) row.setBackgroundResource(R.drawable.bg_d_tile_accent);
    }

    private String agoText(IncidentSnapshot incident, long now) {
        long hours = PendingConfirmations.hoursSince(incident.getUpdatedAtMillis(), now);
        switch (PendingConfirmations.agoOf(hours)) {
            case JUST_NOW: return getString(R.string.pending_ago_now);
            case HOURS: return getString(R.string.pending_ago_hours, (int) hours);
            default: return getString(R.string.pending_ago_days, (int) (hours / 24));
        }
    }

}
