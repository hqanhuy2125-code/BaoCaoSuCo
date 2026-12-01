package com.example.baocaosuco.resident;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.logic.IncidentStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The resident's "to do" box: incidents of the signed-in resident that are Hoàn tất and wait
 * for Đồng ý / Chưa xong. Pure Java; works on the incidents already loaded by the pager.
 */
public final class PendingConfirmations {
    /** How a waiting time is worded: "vừa hoàn tất", "x giờ", "x ngày". */
    public enum Ago { JUST_NOW, HOURS, DAYS }

    private static final long HOUR_MILLIS = 60L * 60 * 1000;

    private PendingConfirmations() { }

    /**
     * Hoàn tất incidents whose residentId is {@code uid}, the one waiting longest first
     * (oldest update time), then by id. Other residents' incidents are never returned.
     */
    public static List<IncidentSnapshot> select(List<IncidentSnapshot> rows, String uid) {
        List<IncidentSnapshot> result = new ArrayList<>();
        if (rows == null || uid == null || uid.isEmpty()) return result;
        for (IncidentSnapshot row : rows) {
            if (row != null && row.getStatus() == IncidentStatus.COMPLETED
                    && uid.equals(row.getResidentId())) {
                result.add(row);
            }
        }
        Collections.sort(result, (a, b) -> a.getUpdatedAtMillis() != b.getUpdatedAtMillis()
                ? Long.compare(a.getUpdatedAtMillis(), b.getUpdatedAtMillis())
                : a.getId().compareTo(b.getId()));
        return result;
    }

    static List<IncidentSnapshot> notificationRows(List<IncidentSnapshot> rows, String uid) {
        List<IncidentSnapshot> pending = select(rows, uid);
        if (rows == null || uid == null || uid.isEmpty()) return pending;
        List<IncidentSnapshot> others = new ArrayList<>();
        for (IncidentSnapshot row : rows) {
            if (row != null && uid.equals(row.getResidentId())
                    && row.getStatus() != IncidentStatus.COMPLETED) {
                others.add(row);
            }
        }
        others.sort((a, b) -> Long.compare(b.getUpdatedAtMillis(), a.getUpdatedAtMillis()));
        pending.addAll(others);
        return pending;
    }

    public static int count(List<IncidentSnapshot> rows, String uid) {
        return select(rows, uid).size();
    }

    /** Whole hours since the last update, never negative. */
    public static long hoursSince(long updatedAtMillis, long nowMillis) {
        return Math.max(0, nowMillis - updatedAtMillis) / HOUR_MILLIS;
    }

    /** Under 1 hour is "just now", under 24 hours is counted in hours, otherwise in days. */
    public static Ago agoOf(long hours) {
        if (hours < 1) return Ago.JUST_NOW;
        if (hours < 24) return Ago.HOURS;
        return Ago.DAYS;
    }
}
