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
import androidx.recyclerview.widget.RecyclerView;

import com.example.baocaosuco.R;
import com.example.baocaosuco.integration.ui.DTag;
import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.IncidentListUi;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.List;

/**
 * "Cần bạn xác nhận": the resident's own Hoàn tất incidents, longest waiting first. It only lists
 * and opens the existing {@link ResidentDetailActivity}, where Đồng ý / Chưa xong already live;
 * it adds no write path. The cards are the shared {@link IncidentAdapter} cards, unchanged.
 */
public class ResidentPendingFragment extends Fragment {
    private IncidentListUi.PageLoader pages;
    private IncidentAdapter adapter;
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

        adapter = new IncidentAdapter(false, incident -> {
            Intent intent = new Intent(requireContext(), ResidentDetailActivity.class);
            intent.putExtra("incident_id", incident.getId());
            startActivity(intent);
        });
        pages = new IncidentListUi.PageLoader(new FirebaseIncidentRepository().residentPages(),
                new IncidentListUi.PageLoader.Listener() {
                    @Override public void onPage(List<IncidentSnapshot> rows, boolean hasMore,
                                                 boolean loading) {
                        showPage(rows, hasMore, loading);
                    }

                    @Override public void onError(List<IncidentSnapshot> rows,
                                                  IncidentRepository.Error error) {
                        showError(rows, error);
                    }
                });
        view.findViewById(R.id.btn_pending_refresh).setOnClickListener(v -> {
            if (pages != null) pages.restart();
        });
        retry.setOnClickListener(v -> pages.restart());
        more.setOnClickListener(v -> pages.openMoreOrStop());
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
        pages.restart();
    }

    @Override
    public void onPause() {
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

    private String uid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    private void showPage(List<IncidentSnapshot> rows, boolean hasMore, boolean loading) {
        if (rows.isEmpty() && loading) { showLoadingOnly(); return; }
        skeleton.setVisibility(View.GONE);
        state.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        more.setVisibility(!loading && hasMore ? View.VISIBLE : View.GONE);
        status.setText(rows.isEmpty() ? "" : getString(loading ? R.string.stats_loading_more
                : hasMore ? R.string.stats_loaded_more : R.string.stats_loaded_note, rows.size()));
        bind(rows, loading);
    }

    private void showError(List<IncidentSnapshot> rows, IncidentRepository.Error error) {
        skeleton.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        more.setVisibility(View.GONE);
        retry.setVisibility(View.VISIBLE);
        if (rows.isEmpty()) {
            list.removeAllViews();
            empty.setVisibility(View.GONE);
            status.setText("");
            state.setText(getString(R.string.stats_error) + "\n" + IncidentUiText.error(error));
            state.setVisibility(View.VISIBLE);
            return;
        }
        state.setVisibility(View.GONE);
        status.setText(getString(R.string.stats_loaded_partial, rows.size()));
        bind(rows, false);
    }

    private void bind(List<IncidentSnapshot> rows, boolean loading) {
        String uid = uid();
        List<IncidentSnapshot> pending = PendingConfirmations.select(rows, uid);
        // The badge reads the same result, so the tab and the bar never disagree.
        PendingCountStore.shared().update(uid, pending.size());
        if (getActivity() instanceof ResidentMainActivity) {
            ((ResidentMainActivity) getActivity()).refreshPendingBadge();
        }

        // Notification style: what waits for the resident first (as before, longest wait first), then
        // the status of the other incidents, newest change first. Built from the loaded incidents only.
        List<IncidentSnapshot> others = new java.util.ArrayList<>();
        for (IncidentSnapshot row : rows) {
            if (row != null && uid != null && uid.equals(row.getResidentId())
                    && !pending.contains(row)) {
                others.add(row);
            }
        }
        java.util.Collections.sort(others, (a, b) -> Long.compare(b.getUpdatedAtMillis(),
                a.getUpdatedAtMillis()));
        List<IncidentSnapshot> shown = new java.util.ArrayList<>(pending);
        shown.addAll(others);

        list.removeAllViews();
        empty.setVisibility(shown.isEmpty() && !loading ? View.VISIBLE : View.GONE);
        if (!loading) {
            status.setText(pending.isEmpty() ? getString(R.string.d_notif_none_unread)
                    : getString(R.string.d_notif_unread, pending.size()));
        }
        long now = System.currentTimeMillis();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (IncidentSnapshot incident : shown) {
            View row = inflater.inflate(R.layout.item_notification, list, false);
            bindNotification(row, incident, pending.contains(incident), now);
            row.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), ResidentDetailActivity.class);
                intent.putExtra("incident_id", incident.getId());
                startActivity(intent);
            });
            list.addView(row);
        }
    }

    private void bindNotification(View row, IncidentSnapshot incident, boolean unread, long now) {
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
        ((TextView) row.findViewById(R.id.tv_notification_time)).setText(unread
                ? agoText(incident, now)
                : android.text.format.DateUtils.getRelativeTimeSpanString(incident.getUpdatedAtMillis(),
                        now, android.text.format.DateUtils.MINUTE_IN_MILLIS));
        DTag.circle((android.widget.ImageView) row.findViewById(R.id.iv_notification_icon), icon, tone);
        row.findViewById(R.id.dot_notification_unread).setVisibility(unread ? View.VISIBLE : View.GONE);
        if (unread) row.setBackgroundResource(R.drawable.bg_d_tile_accent);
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
