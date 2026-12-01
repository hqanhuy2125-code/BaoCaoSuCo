package com.example.baocaosuco.manager;

import static org.junit.Assert.assertEquals;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.logic.IncidentStatus;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ManagerStatisticsTest {
    private static final long HOUR = 60L * 60 * 1000;
    private static final long CREATED = 1_000_000_000_000L;

    private static IncidentSnapshot item(String id, String priority, IncidentStatus status) {
        return new IncidentSnapshot(id, "resident",
                new NewIncidentInput("Title", "Description", "Room A", priority), status,
                status == IncidentStatus.NEW ? null : "Team A",
                CREATED, CREATED + 1, status == IncidentStatus.NEW ? 0 : 1, "event-" + id);
    }

    private static IncidentSnapshot at(String id, String priority, IncidentStatus status,
                                       long created, String assignee) {
        return new IncidentSnapshot(id, "resident",
                new NewIncidentInput("Title " + id, "Description", "Room A", priority), status,
                status == IncidentStatus.NEW ? null : assignee,
                created, created + 1, status == IncidentStatus.NEW ? 0 : 1, "event-" + id);
    }

    @Test public void percentRoundsAndHandlesEmpty() {
        assertEquals(0, ManagerStatistics.percent(3, 0));
        assertEquals(33, ManagerStatistics.percent(1, 3));
        assertEquals(67, ManagerStatistics.percent(2, 3));
        assertEquals(100, ManagerStatistics.percent(5, 5));
    }

    @Test public void mostOverdueIsSortedByDeadlineAndLimited() {
        long now = CREATED + 400 * HOUR;
        List<IncidentSnapshot> rows = new ArrayList<>();
        // Deadlines: URGENT created+4h, NORMAL created+72h, LOW created+168h (all passed at +400h).
        rows.add(at("low", "LOW", IncidentStatus.NEW, CREATED, null));
        rows.add(at("normal", "NORMAL", IncidentStatus.IN_PROGRESS, CREATED, "Team"));
        rows.add(at("urgent", "URGENT", IncidentStatus.ASSIGNED, CREATED, "Team"));
        rows.add(at("done", "URGENT", IncidentStatus.COMPLETED, CREATED, "Team"));
        rows.add(at("fresh", "LOW", IncidentStatus.NEW, now, null));

        List<IncidentSnapshot> top = ManagerStatistics.mostOverdue(rows, now, 5);
        assertEquals(3, top.size());
        assertEquals("urgent", top.get(0).getId());
        assertEquals("normal", top.get(1).getId());
        assertEquals("low", top.get(2).getId());
        assertEquals(2, ManagerStatistics.mostOverdue(rows, now, 2).size());
        assertEquals(0, ManagerStatistics.mostOverdue(rows, now, 0).size());
        assertEquals(0, ManagerStatistics.mostOverdue(null, now, 5).size());
    }

    @Test public void createdPerDayCoversSevenCalendarDays() {
        java.util.TimeZone utc = java.util.TimeZone.getTimeZone("UTC");
        long day = 24 * HOUR;
        long midnight = 1_700_000_000_000L / day * day; // a UTC midnight
        long now = midnight + 10 * HOUR;               // 10:00 UTC "today"
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(at("today-1", "NORMAL", IncidentStatus.NEW, midnight + HOUR, null));
        rows.add(at("today-2", "NORMAL", IncidentStatus.NEW, now, null));
        rows.add(at("yesterday", "NORMAL", IncidentStatus.NEW, midnight - HOUR, null));
        rows.add(at("six-days-ago", "NORMAL", IncidentStatus.NEW, midnight - 6 * day, null));
        rows.add(at("too-old", "NORMAL", IncidentStatus.NEW, midnight - 6 * day - 1, null));
        rows.add(at("future", "NORMAL", IncidentStatus.NEW, midnight + day, null));

        int[] perDay = ManagerStatistics.createdPerDay(rows, now, utc, 7);
        assertEquals(7, perDay.length);
        assertEquals(1, perDay[0]);
        assertEquals(0, perDay[1]);
        assertEquals(0, perDay[4]);
        assertEquals(1, perDay[5]);
        assertEquals(2, perDay[6]);
        assertEquals(0, ManagerStatistics.createdPerDay(null, now, utc, 0).length);
    }

    @Test public void workloadGroupsByAssigneeIgnoringCaseAndClosedWork() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(at("a", "NORMAL", IncidentStatus.ASSIGNED, CREATED, "Minh"));
        rows.add(at("b", "NORMAL", IncidentStatus.IN_PROGRESS, CREATED, " minh "));
        rows.add(at("c", "NORMAL", IncidentStatus.ASSIGNED, CREATED, "Lan"));
        rows.add(at("d", "NORMAL", IncidentStatus.CLOSED, CREATED, "Lan"));
        rows.add(at("e", "NORMAL", IncidentStatus.NEW, CREATED, null));
        rows.add(at("f", "NORMAL", IncidentStatus.COMPLETED, CREATED, "Hoa"));

        List<ManagerStatistics.Workload> workload = ManagerStatistics.workload(rows, 5);
        assertEquals(3, workload.size());
        assertEquals("Minh", workload.get(0).name);
        assertEquals(2, workload.get(0).count);
        // Ties are ordered by name: Hoa then Lan, each with one open incident.
        assertEquals("Hoa", workload.get(1).name);
        assertEquals("Lan", workload.get(2).name);
        assertEquals(1, workload.get(2).count);
        assertEquals(1, ManagerStatistics.workload(rows, 1).size());
        assertEquals(0, ManagerStatistics.workload(null, 5).size());
    }

    @Test public void workloadKeepsAtMostFivePeople() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            rows.add(at("w" + i, "NORMAL", IncidentStatus.ASSIGNED, CREATED, "Person " + i));
        }
        assertEquals(5, ManagerStatistics.workload(rows, 5).size());
    }

    @Test public void averageOpenAgeUsesOnlyOpenIncidents() {
        long now = CREATED + 10 * HOUR;
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(at("a", "NORMAL", IncidentStatus.NEW, CREATED, null));                  // 10h
        rows.add(at("b", "NORMAL", IncidentStatus.IN_PROGRESS, CREATED + 6 * HOUR, "T")); // 4h
        rows.add(at("c", "NORMAL", IncidentStatus.COMPLETED, CREATED, "T"));             // ignored
        rows.add(at("d", "NORMAL", IncidentStatus.CLOSED, CREATED, "T"));                // ignored
        assertEquals(7 * HOUR, ManagerStatistics.averageOpenAgeMillis(rows, now));
        assertEquals(-1, ManagerStatistics.averageOpenAgeMillis(
                Collections.singletonList(at("x", "LOW", IncidentStatus.CLOSED, CREATED, "T")), now));
        assertEquals(-1, ManagerStatistics.averageOpenAgeMillis(null, now));
    }

    @Test public void emptyAndNullListsCountZero() {
        assertEquals(0, ManagerStatistics.count(Collections.emptyList(), CREATED).total());
        ManagerStatistics none = ManagerStatistics.count(null, CREATED);
        assertEquals(0, none.total());
        assertEquals(0, none.overdue());
    }

    @Test public void countsFiveStatusesAndGroupedBuckets() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", "NORMAL", IncidentStatus.NEW));
        rows.add(item("b", "NORMAL", IncidentStatus.NEW));
        rows.add(item("c", "NORMAL", IncidentStatus.ASSIGNED));
        rows.add(item("d", "NORMAL", IncidentStatus.IN_PROGRESS));
        rows.add(item("e", "NORMAL", IncidentStatus.COMPLETED));
        rows.add(item("f", "NORMAL", IncidentStatus.COMPLETED));
        rows.add(item("g", "NORMAL", IncidentStatus.CLOSED));

        ManagerStatistics stats = ManagerStatistics.count(rows, CREATED);
        assertEquals(7, stats.total());
        assertEquals(2, stats.created());
        assertEquals(1, stats.assigned());
        assertEquals(1, stats.inProgress());
        assertEquals(2, stats.completed());
        assertEquals(1, stats.closed());
        assertEquals(3, stats.pending());
        assertEquals(3, stats.finished());
        assertEquals(stats.total(), stats.pending() + stats.inProgress() + stats.finished());
    }

    @Test public void countsThreePriorities() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", "URGENT", IncidentStatus.NEW));
        rows.add(item("b", "URGENT", IncidentStatus.NEW));
        rows.add(item("c", "NORMAL", IncidentStatus.NEW));
        rows.add(item("d", "LOW", IncidentStatus.NEW));
        ManagerStatistics stats = ManagerStatistics.count(rows, CREATED);
        assertEquals(2, stats.urgent());
        assertEquals(1, stats.normal());
        assertEquals(1, stats.low());
    }

    @Test public void overdueFollowsPriorityDeadlineAndIgnoresFinishedWork() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("urgent-open", "URGENT", IncidentStatus.NEW));
        rows.add(item("urgent-progress", "URGENT", IncidentStatus.IN_PROGRESS));
        rows.add(item("urgent-assigned", "URGENT", IncidentStatus.ASSIGNED));
        rows.add(item("urgent-completed", "URGENT", IncidentStatus.COMPLETED));
        rows.add(item("urgent-closed", "URGENT", IncidentStatus.CLOSED));
        rows.add(item("normal-open", "NORMAL", IncidentStatus.NEW));
        rows.add(item("low-open", "LOW", IncidentStatus.NEW));

        // 5h later: only the 4h URGENT deadline has passed; COMPLETED/CLOSED never count.
        assertEquals(3, ManagerStatistics.count(rows, CREATED + 5 * HOUR).overdue());
        // 80h later: URGENT (3) + NORMAL 72h (1); LOW 168h is still on time.
        assertEquals(4, ManagerStatistics.count(rows, CREATED + 80 * HOUR).overdue());
        // 200h later: every open incident is overdue (3 URGENT + NORMAL + LOW).
        assertEquals(5, ManagerStatistics.count(rows, CREATED + 200 * HOUR).overdue());
        // Before any deadline nothing is overdue.
        assertEquals(0, ManagerStatistics.count(rows, CREATED + HOUR).overdue());
    }
}
