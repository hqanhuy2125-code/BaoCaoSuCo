package com.example.baocaosuco.manager;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.logic.IncidentStatus;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Read-only figures over the incidents that are already loaded on the device. They are not
 * global totals: no extra Firestore query is made. Overdue reuses
 * {@link ManagerIncidentCoordinator#isOverdue}, so CLOSED/COMPLETED incidents never count.
 * Everything here is pure Java so it can be unit-tested without Android.
 */
public final class ManagerStatistics {
    /** One assignee and the number of not-yet-closed incidents they hold. */
    public static final class Workload {
        public final String name;
        public final int count;

        Workload(String name, int count) {
            this.name = name;
            this.count = count;
        }
    }

    private final int total;
    private final int created;
    private final int assigned;
    private final int inProgress;
    private final int completed;
    private final int closed;
    private final int overdue;
    private final int urgent;
    private final int normal;
    private final int low;

    private ManagerStatistics(int[] c) {
        total = c[0]; created = c[1]; assigned = c[2]; inProgress = c[3]; completed = c[4];
        closed = c[5]; overdue = c[6]; urgent = c[7]; normal = c[8]; low = c[9];
    }

    public static ManagerStatistics count(List<IncidentSnapshot> rows, long nowMillis) {
        int[] c = new int[10];
        if (rows != null) {
            for (IncidentSnapshot row : rows) {
                if (row == null) continue;
                c[0]++;
                switch (row.getStatus()) {
                    case NEW: c[1]++; break;
                    case ASSIGNED: c[2]++; break;
                    case IN_PROGRESS: c[3]++; break;
                    case COMPLETED: c[4]++; break;
                    case CLOSED: c[5]++; break;
                    default: break;
                }
                if (ManagerIncidentCoordinator.isOverdue(row, nowMillis)) c[6]++;
                String priority = row.getPriority();
                if ("URGENT".equals(priority)) c[7]++;
                else if ("NORMAL".equals(priority)) c[8]++;
                else if ("LOW".equals(priority)) c[9]++;
            }
        }
        return new ManagerStatistics(c);
    }

    public int total() { return total; }
    public int created() { return created; }
    public int assigned() { return assigned; }
    public int inProgress() { return inProgress; }
    public int completed() { return completed; }
    public int closed() { return closed; }
    public int overdue() { return overdue; }
    public int urgent() { return urgent; }
    public int normal() { return normal; }
    public int low() { return low; }

    /** "Chờ xử lý" = Mới + Đã phân công. */
    public int pending() { return created + assigned; }

    /** "Hoàn thành" = Hoàn tất + Đã đóng. */
    public int finished() { return completed + closed; }

    /** Whole-number percentage of {@code part} in {@code whole}; 0 when there is no data. */
    public static int percent(int part, int whole) {
        return whole <= 0 ? 0 : Math.round(part * 100f / whole);
    }

    /** Up to {@code limit} overdue incidents, the earliest deadline (most overdue) first. */
    public static List<IncidentSnapshot> mostOverdue(List<IncidentSnapshot> rows, long nowMillis,
                                                     int limit) {
        List<IncidentSnapshot> result = new ArrayList<>();
        if (rows == null || limit <= 0) return result;
        for (IncidentSnapshot row : rows) {
            if (ManagerIncidentCoordinator.isOverdue(row, nowMillis)) result.add(row);
        }
        Collections.sort(result, Comparator.comparingLong(IncidentSnapshot::getDueAtMillis)
                .thenComparing(IncidentSnapshot::getId));
        return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
    }

    /**
     * Incidents created on each of the last {@code days} calendar days in {@code zone}, ending
     * with today (index {@code days - 1}). Future-dated rows are ignored.
     */
    public static int[] createdPerDay(List<IncidentSnapshot> rows, long nowMillis, TimeZone zone,
                                      int days) {
        int[] result = new int[Math.max(days, 0)];
        if (rows == null || days <= 0) return result;
        Calendar start = Calendar.getInstance(zone, Locale.ROOT);
        start.setTimeInMillis(nowMillis);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        long[] dayStarts = new long[days + 1];
        Calendar cursor = (Calendar) start.clone();
        cursor.add(Calendar.DAY_OF_YEAR, -(days - 1));
        for (int i = 0; i <= days; i++) {
            dayStarts[i] = cursor.getTimeInMillis();
            cursor.add(Calendar.DAY_OF_YEAR, 1);
        }
        for (IncidentSnapshot row : rows) {
            if (row == null) continue;
            long created = row.getCreatedAtMillis();
            if (created < dayStarts[0] || created >= dayStarts[days]) continue;
            for (int i = days - 1; i >= 0; i--) {
                if (created >= dayStarts[i]) {
                    result[i]++;
                    break;
                }
            }
        }
        return result;
    }

    /**
     * Not-yet-closed incidents grouped by the free-text assignee (trimmed, case-insensitive).
     * At most {@code limit} entries, the busiest first.
     */
    public static List<Workload> workload(List<IncidentSnapshot> rows, int limit) {
        List<Workload> result = new ArrayList<>();
        if (rows == null || limit <= 0) return result;
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (IncidentSnapshot row : rows) {
            if (row == null || row.getStatus() == IncidentStatus.CLOSED) continue;
            String assignee = row.getAssignedTo();
            if (assignee == null || assignee.trim().isEmpty()) continue;
            String name = assignee.trim();
            String key = name.toLowerCase(Locale.ROOT);
            if (!names.containsKey(key)) names.put(key, name);
            counts.put(key, counts.containsKey(key) ? counts.get(key) + 1 : 1);
        }
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            result.add(new Workload(names.get(entry.getKey()), entry.getValue()));
        }
        Collections.sort(result, (a, b) -> a.count != b.count
                ? Integer.compare(b.count, a.count) : a.name.compareToIgnoreCase(b.name));
        return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
    }

    /**
     * Mean age (now - createdAt) of open incidents (Mới, Đã phân công, Đang xử lý), or -1 when
     * none are open.
     */
    public static long averageOpenAgeMillis(List<IncidentSnapshot> rows, long nowMillis) {
        if (rows == null) return -1;
        long sum = 0;
        int open = 0;
        for (IncidentSnapshot row : rows) {
            if (row == null) continue;
            IncidentStatus status = row.getStatus();
            if (status == IncidentStatus.NEW || status == IncidentStatus.ASSIGNED
                    || status == IncidentStatus.IN_PROGRESS) {
                sum += Math.max(0, nowMillis - row.getCreatedAtMillis());
                open++;
            }
        }
        return open == 0 ? -1 : sum / open;
    }
}
