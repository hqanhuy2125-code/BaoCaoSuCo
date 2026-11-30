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

public class PendingConfirmationsTest {
    private static final long HOUR = 60L * 60 * 1000;
    private static final long CREATED = 1_000_000_000_000L;

    private static IncidentSnapshot item(String id, String resident, IncidentStatus status,
                                         long updated) {
        return new IncidentSnapshot(id, resident,
                new NewIncidentInput("Title " + id, "Description", "Room A", "NORMAL"), status,
                status == IncidentStatus.NEW ? null : "Team A", CREATED, updated,
                status == IncidentStatus.NEW ? 0 : 1, "event-" + id);
    }

    @Test public void emptyNullAndUnknownUserGiveNothing() {
        assertTrue(PendingConfirmations.select(Collections.emptyList(), "me").isEmpty());
        assertTrue(PendingConfirmations.select(null, "me").isEmpty());
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", "me", IncidentStatus.COMPLETED, CREATED + 1));
        assertTrue(PendingConfirmations.select(rows, null).isEmpty());
        assertTrue(PendingConfirmations.select(rows, "").isEmpty());
        assertEquals(0, PendingConfirmations.count(null, "me"));
    }

    @Test public void onlyCompletedIncidentsAreListed() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("new", "me", IncidentStatus.NEW, CREATED));
        rows.add(item("assigned", "me", IncidentStatus.ASSIGNED, CREATED + 1));
        rows.add(item("progress", "me", IncidentStatus.IN_PROGRESS, CREATED + 2));
        rows.add(item("done", "me", IncidentStatus.COMPLETED, CREATED + 3));
        rows.add(item("closed", "me", IncidentStatus.CLOSED, CREATED + 4));
        List<IncidentSnapshot> pending = PendingConfirmations.select(rows, "me");
        assertEquals(1, pending.size());
        assertEquals("done", pending.get(0).getId());
        assertEquals(1, PendingConfirmations.count(rows, "me"));
    }

    @Test public void otherResidentsIncidentsAreNeverMixedIn() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("mine", "me", IncidentStatus.COMPLETED, CREATED + 1));
        rows.add(item("theirs", "someone-else", IncidentStatus.COMPLETED, CREATED + 2));
        List<IncidentSnapshot> pending = PendingConfirmations.select(rows, "me");
        assertEquals(1, pending.size());
        assertEquals("mine", pending.get(0).getId());
        assertEquals(0, PendingConfirmations.count(rows, "nobody"));
    }

    @Test public void longestWaitingComesFirst() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("recent", "me", IncidentStatus.COMPLETED, CREATED + 50 * HOUR));
        rows.add(item("oldest", "me", IncidentStatus.COMPLETED, CREATED + HOUR));
        rows.add(item("middle", "me", IncidentStatus.COMPLETED, CREATED + 10 * HOUR));
        List<IncidentSnapshot> pending = PendingConfirmations.select(rows, "me");
        assertEquals("oldest", pending.get(0).getId());
        assertEquals("middle", pending.get(1).getId());
        assertEquals("recent", pending.get(2).getId());
    }

    @Test public void equalUpdateTimesAreOrderedById() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("b", "me", IncidentStatus.COMPLETED, CREATED + HOUR));
        rows.add(item("a", "me", IncidentStatus.COMPLETED, CREATED + HOUR));
        assertEquals("a", PendingConfirmations.select(rows, "me").get(0).getId());
    }

    @Test public void waitingTimeIsWordedByBucket() {
        assertEquals(0, PendingConfirmations.hoursSince(CREATED, CREATED));
        assertEquals(0, PendingConfirmations.hoursSince(CREATED, CREATED + HOUR - 1));
        assertEquals(1, PendingConfirmations.hoursSince(CREATED, CREATED + HOUR));
        assertEquals(0, PendingConfirmations.hoursSince(CREATED + HOUR, CREATED)); // clock skew
        assertEquals(PendingConfirmations.Ago.JUST_NOW, PendingConfirmations.agoOf(0));
        assertEquals(PendingConfirmations.Ago.HOURS, PendingConfirmations.agoOf(1));
        assertEquals(PendingConfirmations.Ago.HOURS, PendingConfirmations.agoOf(23));
        assertEquals(PendingConfirmations.Ago.DAYS, PendingConfirmations.agoOf(24));
        assertEquals(PendingConfirmations.Ago.DAYS, PendingConfirmations.agoOf(100));
    }
}
