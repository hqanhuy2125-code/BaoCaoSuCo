package com.example.baocaosuco.resident;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.logic.IncidentStatus;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TrackedIncidentsTest {
    private static final long HOUR = 60L * 60 * 1000;
    private static final long CREATED = 1_000_000_000_000L;

    private static IncidentSnapshot item(String id, String resident, String priority,
                                         IncidentStatus status, long created) {
        return new IncidentSnapshot(id, resident,
                new NewIncidentInput("Title " + id, "Description", "Room A", priority), status,
                status == IncidentStatus.NEW ? null : "Team A", created, created + 1,
                status == IncidentStatus.NEW ? 0 : 1, "event-" + id);
    }

    @Test public void emptyNullAndUnknownUserGiveNothing() {
        assertTrue(TrackedIncidents.select(Collections.emptyList(), "me", CREATED).isEmpty());
        assertTrue(TrackedIncidents.select(null, "me", CREATED).isEmpty());
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", "me", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        assertTrue(TrackedIncidents.select(rows, null, CREATED).isEmpty());
        assertTrue(TrackedIncidents.select(rows, "", CREATED).isEmpty());
    }

    @Test public void onlyNewAssignedAndInProgressAreTracked() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("new", "me", "NORMAL", IncidentStatus.NEW, CREATED));
        rows.add(item("assigned", "me", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        rows.add(item("progress", "me", "NORMAL", IncidentStatus.IN_PROGRESS, CREATED));
        rows.add(item("done", "me", "NORMAL", IncidentStatus.COMPLETED, CREATED));
        rows.add(item("closed", "me", "NORMAL", IncidentStatus.CLOSED, CREATED));
        List<IncidentSnapshot> tracked = TrackedIncidents.select(rows, "me", CREATED);
        assertEquals(3, tracked.size());
        for (IncidentSnapshot incident : tracked) {
            assertTrue(!incident.getId().equals("done") && !incident.getId().equals("closed"));
        }
    }

    @Test public void otherResidentsIncidentsAreNeverMixedIn() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("mine", "me", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        rows.add(item("theirs", "someone-else", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        List<IncidentSnapshot> tracked = TrackedIncidents.select(rows, "me", CREATED);
        assertEquals(1, tracked.size());
        assertEquals("mine", tracked.get(0).getId());
    }

    @Test public void overdueFirstThenNearestDeadline() {
        long now = CREATED + 100 * HOUR;
        List<IncidentSnapshot> rows = new ArrayList<>();
        // NORMAL due CREATED+72h (overdue 28h), LOW due CREATED+168h (68h left),
        // URGENT created at now due now+4h (4h left), URGENT created CREATED due CREATED+4h (96h overdue).
        rows.add(item("low-left", "me", "LOW", IncidentStatus.ASSIGNED, CREATED));
        rows.add(item("urgent-left", "me", "URGENT", IncidentStatus.IN_PROGRESS, now));
        rows.add(item("normal-late", "me", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        rows.add(item("urgent-late", "me", "URGENT", IncidentStatus.ASSIGNED, CREATED));
        List<IncidentSnapshot> tracked = TrackedIncidents.select(rows, "me", now);
        assertEquals("urgent-late", tracked.get(0).getId());   // 96h overdue, the longest
        assertEquals("normal-late", tracked.get(1).getId());   // 28h overdue
        assertEquals("urgent-left", tracked.get(2).getId());   // 4h left
        assertEquals("low-left", tracked.get(3).getId());      // 68h left
        assertTrue(TrackedIncidents.isOverdue(tracked.get(0), now));
        assertTrue(!TrackedIncidents.isOverdue(tracked.get(3), now));
    }

    @Test public void equalDeadlinesAreOrderedById() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("b", "me", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        rows.add(item("a", "me", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        assertEquals("a", TrackedIncidents.select(rows, "me", CREATED).get(0).getId());
    }

    @Test public void timeLeftIsWordedByBucket() {
        long due = CREATED;
        assertEquals(TrackedIncidents.Kind.LEFT_UNDER_HOUR, TrackedIncidents.kindOf(due, due));      // exactly now
        assertEquals(TrackedIncidents.Kind.LEFT_UNDER_HOUR, TrackedIncidents.kindOf(due, due - HOUR + 1));
        assertEquals(TrackedIncidents.Kind.LEFT_HOURS, TrackedIncidents.kindOf(due, due - HOUR));
        assertEquals(1, TrackedIncidents.amountOf(due, due - HOUR));
        assertEquals(TrackedIncidents.Kind.LEFT_HOURS, TrackedIncidents.kindOf(due, due - 23 * HOUR));
        assertEquals(23, TrackedIncidents.amountOf(due, due - 23 * HOUR));
        assertEquals(TrackedIncidents.Kind.LEFT_DAYS, TrackedIncidents.kindOf(due, due - 24 * HOUR));
        assertEquals(1, TrackedIncidents.amountOf(due, due - 24 * HOUR));
        assertEquals(3, TrackedIncidents.amountOf(due, due - 80 * HOUR));
    }

    @Test public void overdueIsWordedByBucket() {
        long due = CREATED;
        assertEquals(TrackedIncidents.Kind.OVERDUE_JUST, TrackedIncidents.kindOf(due, due + 1));
        assertEquals(TrackedIncidents.Kind.OVERDUE_JUST, TrackedIncidents.kindOf(due, due + HOUR - 1));
        assertEquals(TrackedIncidents.Kind.OVERDUE_HOURS, TrackedIncidents.kindOf(due, due + HOUR));
        assertEquals(5, TrackedIncidents.amountOf(due, due + 5 * HOUR));
        assertEquals(TrackedIncidents.Kind.OVERDUE_HOURS, TrackedIncidents.kindOf(due, due + 23 * HOUR));
        assertEquals(TrackedIncidents.Kind.OVERDUE_DAYS, TrackedIncidents.kindOf(due, due + 24 * HOUR));
        assertEquals(2, TrackedIncidents.amountOf(due, due + 50 * HOUR));
        assertEquals(0, TrackedIncidents.amountOf(due, due + 1));
    }

    @Test public void urgencyIsGreenYellowRed() {
        long due = CREATED;
        assertEquals(TrackedIncidents.Urgency.OK, TrackedIncidents.urgencyOf(due, due - 24 * HOUR - 1));
        assertEquals(TrackedIncidents.Urgency.SOON, TrackedIncidents.urgencyOf(due, due - 24 * HOUR));
        assertEquals(TrackedIncidents.Urgency.SOON, TrackedIncidents.urgencyOf(due, due));
        assertEquals(TrackedIncidents.Urgency.OVERDUE, TrackedIncidents.urgencyOf(due, due + 1));
    }

    @Test public void summaryCountsAndFilterKeepOrder() {
        long now = CREATED + 100 * HOUR;
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("low-left", "me", "LOW", IncidentStatus.ASSIGNED, CREATED));
        rows.add(item("normal-late", "me", "NORMAL", IncidentStatus.ASSIGNED, CREATED));
        rows.add(item("urgent-late", "me", "URGENT", IncidentStatus.ASSIGNED, CREATED));
        List<IncidentSnapshot> tracked = TrackedIncidents.select(rows, "me", now);
        assertEquals(3, tracked.size());
        assertEquals(2, TrackedIncidents.overdueCount(tracked, now));
        List<IncidentSnapshot> late = TrackedIncidents.filter(tracked, true, now);
        assertEquals(2, late.size());
        assertEquals("urgent-late", late.get(0).getId());
        assertEquals(3, TrackedIncidents.filter(tracked, false, now).size());
        assertEquals(0, TrackedIncidents.overdueCount(null, now));
        assertTrue(TrackedIncidents.filter(null, true, now).isEmpty());
    }

    @Test public void stepsFollowTheLifeCycleOfFive() {
        assertEquals(5, TrackedIncidents.STEPS);
        assertEquals(1, TrackedIncidents.stepOf(IncidentStatus.NEW));
        assertEquals(2, TrackedIncidents.stepOf(IncidentStatus.ASSIGNED));
        assertEquals(3, TrackedIncidents.stepOf(IncidentStatus.IN_PROGRESS));
        assertEquals(4, TrackedIncidents.stepOf(IncidentStatus.COMPLETED));
        assertEquals(5, TrackedIncidents.stepOf(IncidentStatus.CLOSED));
        assertEquals(0, TrackedIncidents.stepOf(null));
    }
}
