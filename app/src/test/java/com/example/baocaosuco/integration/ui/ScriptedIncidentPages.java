package com.example.baocaosuco.integration.ui;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.data.repository.IncidentRepository;
import com.example.baocaosuco.logic.IncidentStatus;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

/** In-memory fixture for UI pagination. Each reply corresponds to one requested cursor. */
public final class ScriptedIncidentPages implements IncidentRepository.PageSource,
        IncidentListUi.PageLoader.Listener {
    public static final class Cursor implements IncidentRepository.PageCursor { }

    private final ArrayDeque<IncidentRepository.Callback<IncidentRepository.Page>> requests =
            new ArrayDeque<>();
    public final IncidentListUi.PageLoader loader = new IncidentListUi.PageLoader(this, this);
    public IncidentRepository.PageCursor requestedCursor;
    public IncidentRepository.Error error;
    public List<IncidentSnapshot> rows;
    public boolean hasMore;
    public boolean loading;

    @Override public void load(IncidentRepository.PageCursor after,
                               IncidentRepository.Callback<IncidentRepository.Page> callback) {
        requestedCursor = after;
        requests.add(callback);
    }

    @Override public void onPage(List<IncidentSnapshot> snapshot, boolean hasMore, boolean loading) {
        rows = snapshot;
        this.hasMore = hasMore;
        this.loading = loading;
        error = null;
    }

    @Override public void onError(List<IncidentSnapshot> snapshot, IncidentRepository.Error error) {
        rows = snapshot;
        this.error = error;
        loading = false;
    }

    public int requestCount() { return requests.size(); }

    public void reply(Cursor next, IncidentSnapshot... items) {
        requests.remove().onSuccess(new IncidentRepository.Page(Arrays.asList(items), next));
    }

    public void fail(IncidentRepository.Error error) {
        requests.remove().onError(error);
    }

    public static IncidentSnapshot incident(String id, String uid, IncidentStatus status, String handler) {
        return new IncidentSnapshot(id, uid, new NewIncidentInput("Title", "Description", "Room", "NORMAL"),
                status, handler, 100, 200, status == IncidentStatus.NEW ? 0 : 1, "event-" + id);
    }
}
