package com.example.baocaosuco.manager;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.logic.IncidentStatus;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Derives "handlers" from the free-text {@code assignedTo} of the incidents that are already
 * loaded. There is no handler record in the backend, so everything here is inferred and must be
 * shown as "theo tên nhập khi phân công". It is the single place that knows how handlers are
 * derived, so a real handler source can replace it later without touching the screens.
 * Pure Java: no Android, no Firebase.
 */
public final class HandlerDirectory {
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");

    /** One inferred handler and the figures of the incidents assigned to that name. */
    public static final class Handler {
        private final String key;
        private final String displayName;
        private final int total;
        private final int holding;
        private final int overdue;
        private final int created;
        private final int assigned;
        private final int inProgress;
        private final int completed;
        private final int closed;
        private final long averageHoldingAgeMillis;
        private final long lastUpdatedAtMillis;

        Handler(String key, String displayName, int[] c, long averageHoldingAgeMillis,
                long lastUpdatedAtMillis) {
            this.key = key;
            this.displayName = displayName;
            total = c[0]; holding = c[1]; overdue = c[2]; created = c[3]; assigned = c[4];
            inProgress = c[5]; completed = c[6]; closed = c[7];
            this.averageHoldingAgeMillis = averageHoldingAgeMillis;
            this.lastUpdatedAtMillis = lastUpdatedAtMillis;
        }

        public String key() { return key; }
        public String displayName() { return displayName; }
        /** Incidents ever assigned to this name (among the loaded ones). */
        public int total() { return total; }
        /** Incidents not yet Đã đóng. */
        public int holding() { return holding; }
        /** Overdue per {@link ManagerIncidentCoordinator#isOverdue}; Đã đóng never counts. */
        public int overdue() { return overdue; }
        public int created() { return created; }
        public int assigned() { return assigned; }
        public int inProgress() { return inProgress; }
        public int completed() { return completed; }
        public int closed() { return closed; }
        /** Hoàn tất + Đã đóng. */
        public int finished() { return completed + closed; }
        /** Mean age of the held incidents, or -1 when this handler holds none. */
        public long averageHoldingAgeMillis() { return averageHoldingAgeMillis; }
        /** "Cập nhật gần nhất": latest update time among the incidents of this name. It is NOT the time of assignment, which the backend does not store. */
        public long lastUpdatedAtMillis() { return lastUpdatedAtMillis; }
    }

    private HandlerDirectory() { }

    /** trim, collapse whitespace, Unicode NFC and lower-case for vi-VN. Empty when no name. */
    public static String normalizeKey(String name) {
        if (name == null) return "";
        String collapsed = Normalizer.normalize(name, Normalizer.Form.NFC).trim()
                .replaceAll("\\s+", " ");
        return collapsed.toLowerCase(VIETNAMESE);
    }

    private static String collapse(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).trim().replaceAll("\\s+", " ");
    }

    /**
     * Groups the incidents by normalized assignee. Sorted by overdue (desc), holding (desc),
     * then name. Incidents without an assignee are ignored.
     */
    public static List<Handler> build(List<IncidentSnapshot> rows, long nowMillis) {
        if (rows == null) return new ArrayList<>();
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, long[]> times = new LinkedHashMap<>(); // [ageSum, holdingForAge, lastUpdated, nameStamp]
        for (IncidentSnapshot row : rows) {
            if (row == null || row.getAssignedTo() == null) continue;
            String key = normalizeKey(row.getAssignedTo());
            if (key.isEmpty()) continue;
            int[] c = counts.get(key);
            if (c == null) {
                c = new int[8];
                counts.put(key, c);
                times.put(key, new long[]{0, 0, Long.MIN_VALUE, Long.MIN_VALUE});
            }
            long[] t = times.get(key);
            c[0]++;
            IncidentStatus status = row.getStatus();
            if (status != IncidentStatus.CLOSED) {
                c[1]++;
                t[0] += Math.max(0, nowMillis - row.getCreatedAtMillis());
                t[1]++;
            }
            if (ManagerIncidentCoordinator.isOverdue(row, nowMillis)) c[2]++;
            switch (status) {
                case NEW: c[3]++; break;
                case ASSIGNED: c[4]++; break;
                case IN_PROGRESS: c[5]++; break;
                case COMPLETED: c[6]++; break;
                case CLOSED: c[7]++; break;
                default: break;
            }
            long updated = row.getUpdatedAtMillis();
            if (updated > t[2]) t[2] = updated;
            // The display name is the spelling used most recently.
            if (updated >= t[3]) {
                t[3] = updated;
                names.put(key, collapse(row.getAssignedTo()));
            }
        }
        List<Handler> result = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : counts.entrySet()) {
            long[] t = times.get(entry.getKey());
            long average = t[1] == 0 ? -1 : t[0] / t[1];
            result.add(new Handler(entry.getKey(), names.get(entry.getKey()), entry.getValue(),
                    average, t[2]));
        }
        Collections.sort(result, (a, b) -> {
            if (a.overdue != b.overdue) return Integer.compare(b.overdue, a.overdue);
            if (a.holding != b.holding) return Integer.compare(b.holding, a.holding);
            return a.displayName.compareToIgnoreCase(b.displayName);
        });
        return result;
    }

    /** Keeps handlers whose name contains the query (same normalization as the key). */
    public static List<Handler> filter(List<Handler> handlers, String query) {
        List<Handler> result = new ArrayList<>();
        if (handlers == null) return result;
        String needle = normalizeKey(query);
        for (Handler handler : handlers) {
            if (needle.isEmpty() || handler.key.contains(needle)) result.add(handler);
        }
        return result;
    }

    /** The handler with this normalized key, or null. */
    public static Handler find(List<Handler> handlers, String key) {
        if (handlers == null || key == null) return null;
        for (Handler handler : handlers) {
            if (handler.key.equals(key)) return handler;
        }
        return null;
    }

    /** The incidents assigned to the given key, earliest deadline first. */
    public static List<IncidentSnapshot> incidentsOf(List<IncidentSnapshot> rows, String key) {
        List<IncidentSnapshot> result = new ArrayList<>();
        if (rows == null || key == null) return result;
        for (IncidentSnapshot row : rows) {
            if (row != null && row.getAssignedTo() != null
                    && key.equals(normalizeKey(row.getAssignedTo()))) {
                result.add(row);
            }
        }
        Collections.sort(result, (a, b) -> a.getDueAtMillis() != b.getDueAtMillis()
                ? Long.compare(a.getDueAtMillis(), b.getDueAtMillis()) : a.getId().compareTo(b.getId()));
        return result;
    }

    /** Number of loaded incidents still in the Mới status (nobody assigned yet). */
    public static int unassignedCount(List<IncidentSnapshot> rows) {
        int count = 0;
        if (rows == null) return 0;
        for (IncidentSnapshot row : rows) {
            if (row != null && row.getStatus() == IncidentStatus.NEW) count++;
        }
        return count;
    }
}
