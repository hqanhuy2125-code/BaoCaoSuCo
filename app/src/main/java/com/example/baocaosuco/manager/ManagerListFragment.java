package com.example.baocaosuco.manager;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.baocaosuco.R;
import com.example.baocaosuco.data.repository.FirebaseIncidentRepository;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.integration.ui.IncidentListUi;
import com.example.baocaosuco.integration.ui.IncidentUiText;
import android.widget.Toast;
import java.util.Collections;

public class ManagerListFragment extends Fragment {
    private IncidentListUi.PageLoader pages;
    private IncidentListUi ui;
    private IncidentRepository.PageSource source;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable scheduledRefresh = () -> refreshHead(false);
    private int foregroundSession;
    private boolean refreshing;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle state) {
        View view = inflater.inflate(R.layout.fragment_manager_list, container, false);
        ui = new IncidentListUi(view, true, this::reload, incident -> {
            Intent intent = new Intent(requireContext(), ManagerDetailActivity.class);
            intent.putExtra("incident_id", incident.getId());
            startActivity(intent);
        });
        source = new FirebaseIncidentRepository().managerPages();
        pages = ui.bindPaging(source);
        view.findViewById(R.id.btn_manager_refresh).setOnClickListener(v -> refreshHead(true));
        ui.setOnFilterChanged(filter -> ((ManagerMainActivity) requireActivity())
                .showListNavigation(filter == R.id.chip_mgr_overdue));
        if (state != null) ui.restoreSortMode(state.getString("manager_sort"));
        return view;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        if (ui != null) state.putString("manager_sort", ui.sortMode());
    }

    @Override
    public void onResume() {
        super.onResume();
        reload();
        scheduleRefresh();
    }

    @Override
    public void onPause() {
        foregroundSession++;
        refreshing = false;
        handler.removeCallbacks(scheduledRefresh);
        pages.clear();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        pages.clear();
        pages = null;
        ui = null;
        source = null;
        super.onDestroyView();
    }

    private void reload() { pages.restart(); }

    private void scheduleRefresh() {
        handler.removeCallbacks(scheduledRefresh);
        if (isResumed()) handler.postDelayed(scheduledRefresh, 15_000);
    }

    private void refreshHead(boolean manual) {
        if (pages == null || !isResumed() || refreshing) return;
        handler.removeCallbacks(scheduledRefresh);
        refreshing = true;
        int session = foregroundSession;
        source.load(null, new IncidentRepository.Callback<IncidentRepository.Page>() {
            @Override public void onSuccess(IncidentRepository.Page page) {
                if (session != foregroundSession || pages == null) return;
                if (page == null) {
                    onError(IncidentRepository.Error.UNKNOWN);
                    return;
                }
                refreshing = false;
                pages.reconcileHead(page.rows);
                scheduleRefresh();
            }

            @Override public void onError(IncidentRepository.Error error) {
                if (session != foregroundSession || pages == null) return;
                refreshing = false;
                if (error == IncidentRepository.Error.AUTH_REQUIRED
                        || error == IncidentRepository.Error.PERMISSION_DENIED) {
                    pages.clear();
                    ui.showPageError(Collections.emptyList(), error);
                    return;
                }
                if (manual) Toast.makeText(requireContext(), IncidentUiText.error(error), Toast.LENGTH_SHORT).show();
                scheduleRefresh();
            }
        });
    }

    void showOverdue() { if (ui != null) ui.showOverdue(); }
    void showAll() { if (ui != null) ui.showAll(); }
}
