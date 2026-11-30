package com.example.baocaosuco.resident;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.logic.IncidentStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The resident's "follow up" list: own incidents that are Mới, Đã phân công or Đang xử lý,
 * overdue ones first. Time is always passed in, so nothing here reads the clock. Pure Java.
 * Hoàn tất and Đã đóng are deliberately not part of this list.
 */
public final class TrackedIncidents {
    /** Steps of the whole life cycle: Mới, Đã phân công, Đang xử lý, Hoàn tất, Đã đóng. */
    public static final int STEPS = 5;

    /** How the time to the deadline is worded. */
    public enum Kind {
        LEFT_UNDER_HOUR, LEFT_HOURS, LEFT_DAYS, OVERDUE_JUST, OVERDUE_HOURS, OVERDUE_DAYS
    }

    private static final long HOUR_MILLIS = 60L * 60 * 1000;

    private TrackedIncidents() { }

    /** Mới, Đã phân công or Đang xử lý. */
    public static boolean isTracked(IncidentStatus status) {
        return tracked(status);
    }

    private static boolean tracked(IncidentStatus status) {
        return status == IncidentStatus.NEW || status == IncidentStatus.ASSIGNED
                || status == IncidentStatus.IN_PROGRESS;
    }

    /** Past the deadline (dueAt) at {@code nowMillis}. */
    public static boolean isOverdue(IncidentSnapshot incident, long nowMillis) {
        return incident != null && nowMillis > incident.getDueAtMillis();
    }

    /**
     * The uid's own tracked incidents: overdue first (the longest overdue on top), then by the
     * nearest deadline; ties by id. Other residents' incidents are never returned.
     */
    public static List<IncidentSnapshot> select(List<IncidentSnapshot> rows, String uid, long nowMillis) {
        List<IncidentSnapshot> result = new ArrayList<>();
        if (rows == null || uid == null || uid.isEmpty()) return result;
        for (IncidentSnapshot row : rows) {
            if (row != null && tracked(row.getStatus()) && uid.equals(row.getResidentId())) {
                result.add(row);
            }
        }
        Collections.sort(result, (a, b) -> {
            boolean overdueA = isOverdue(a, nowMillis);
            boolean overdueB = isOverdue(b, nowMillis);
            if (overdueA != overdueB) return overdueA ? -1 : 1;
            if (a.getDueAtMillis() != b.getDueAtMillis()) {
                return Long.compare(a.getDueAtMillis(), b.getDueAtMillis());
            }
            return a.getId().compareTo(b.getId());
        });
        return result;
    }

    /** Wording of the time left or overdue; a deadline exactly now still counts as "left". */
    public static Kind kindOf(long dueAtMillis, long nowMillis) {
        long diff = dueAtMillis - nowMillis;
        if (diff >= 0) {
            long hours = diff / HOUR_MILLIS;
            if (hours < 1) return Kind.LEFT_UNDER_HOUR;
            return hours < 24 ? Kind.LEFT_HOURS : Kind.LEFT_DAYS;
        }
        long hours = (nowMillis - dueAtMillis) / HOUR_MILLIS;
        if (hours < 1) return Kind.OVERDUE_JUST;
        return hours < 24 ? Kind.OVERDUE_HOURS : Kind.OVERDUE_DAYS;
    }

    /** The number shown with the {@link Kind}: whole hours or whole days (0 under one hour). */
    public static int amountOf(long dueAtMillis, long nowMillis) {
        long hours = Math.abs(dueAtMillis - nowMillis) / HOUR_MILLIS;
        switch (kindOf(dueAtMillis, nowMillis)) {
            case LEFT_HOURS:
            case OVERDUE_HOURS:
                return (int) hours;
            case LEFT_DAYS:
            case OVERDUE_DAYS:
                return (int) (hours / 24);
            default:
                return 0;
        }
    }

    /** Colour class of the countdown pill: more than 24h left, up to 24h left, past the deadline. */
    public enum Urgency { OK, SOON, OVERDUE }

    public static Urgency urgencyOf(long dueAtMillis, long nowMillis) {
        if (nowMillis > dueAtMillis) return Urgency.OVERDUE;
        return dueAtMillis - nowMillis <= 24 * HOUR_MILLIS ? Urgency.SOON : Urgency.OK;
    }

    /** How many of the (already selected) incidents are past their deadline. */
    public static int overdueCount(List<IncidentSnapshot> tracked, long nowMillis) {
        int count = 0;
        if (tracked == null) return 0;
        for (IncidentSnapshot row : tracked) if (isOverdue(row, nowMillis)) count++;
        return count;
    }

    /** The overdue ones only, or all of them; the order is kept. */
    public static List<IncidentSnapshot> filter(List<IncidentSnapshot> tracked, boolean overdueOnly,
                                                long nowMillis) {
        List<IncidentSnapshot> result = new ArrayList<>();
        if (tracked == null) return result;
        for (IncidentSnapshot row : tracked) {
            if (!overdueOnly || isOverdue(row, nowMillis)) result.add(row);
        }
        return result;
    }

    /** Position in the life cycle, 1 (Mới) to {@link #STEPS} (Đã đóng). */
    public static int stepOf(IncidentStatus status) {
        if (status == null) return 0;
        switch (status) {
            case NEW: return 1;
            case ASSIGNED: return 2;
            case IN_PROGRESS: return 3;
            case COMPLETED: return 4;
            case CLOSED: return 5;
            default: return 0;
        }
    }
}
