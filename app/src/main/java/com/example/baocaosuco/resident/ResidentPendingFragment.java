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

        list.removeAllViews();
        empty.setVisibility(pending.isEmpty() && !loading ? View.VISIBLE : View.GONE);
        adapter.setItems(pending);
        @SuppressWarnings({"unchecked", "rawtypes"})
        RecyclerView.Adapter generic = adapter;
        long now = System.currentTimeMillis();
        for (int i = 0; i < pending.size(); i++) {
            RecyclerView.ViewHolder holder = generic.createViewHolder(list, 0);
            generic.bindViewHolder(holder, i);
            // One line above the unchanged card; the card keeps its own click to the detail.
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.VERTICAL);
            TextView ago = new TextView(requireContext());
            ago.setText(agoText(pending.get(i), now));
            ago.setTextSize(12);
            ago.setPadding(Math.round(4 * getResources().getDisplayMetrics().density),
                    Math.round(8 * getResources().getDisplayMetrics().density), 0, 0);
            ago.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),
                    R.color.f7_completed_fg));
            row.addView(ago);
            row.addView(holder.itemView);
            list.addView(row);
        }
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
