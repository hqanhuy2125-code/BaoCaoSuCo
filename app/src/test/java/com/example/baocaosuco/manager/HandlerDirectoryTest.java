package com.example.baocaosuco.manager;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.baocaosuco.data.incident.IncidentSnapshot;
import com.example.baocaosuco.data.incident.NewIncidentInput;
import com.example.baocaosuco.logic.IncidentStatus;

import org.junit.Test;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class HandlerDirectoryTest {
    private static final long HOUR = 60L * 60 * 1000;
    private static final long CREATED = 1_000_000_000_000L;

    private static IncidentSnapshot item(String id, String priority, IncidentStatus status,
                                         String assignee, long created, long updated) {
        return new IncidentSnapshot(id, "resident",
                new NewIncidentInput("Title " + id, "Description", "Room A", priority), status,
                status == IncidentStatus.NEW ? null : assignee, created, updated,
                status == IncidentStatus.NEW ? 0 : 1, "event-" + id);
    }

    private static IncidentSnapshot item(String id, IncidentStatus status, String assignee) {
        return item(id, "NORMAL", status, assignee, CREATED, CREATED + 1);
    }

    @Test public void normalizeKeyIgnoresCaseSpacesAndUnicodeForm() {
        assertEquals("minh", HandlerDirectory.normalizeKey("  MINH "));
        assertEquals("nguyễn văn an", HandlerDirectory.normalizeKey("Nguyễn   Văn\tAn"));
        String decomposed = Normalizer.normalize("Nguyễn Văn An", Normalizer.Form.NFD);
        assertEquals(HandlerDirectory.normalizeKey("Nguyễn Văn An"),
                HandlerDirectory.normalizeKey(decomposed));
        assertEquals("", HandlerDirectory.normalizeKey(null));
        assertEquals("", HandlerDirectory.normalizeKey("   "));
    }

    @Test public void differentVietnameseDiacriticsAreDifferentPeople() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", IncidentStatus.ASSIGNED, "Nguyen Van An"));
        rows.add(item("b", IncidentStatus.ASSIGNED, "Nguyễn Văn An"));
        assertEquals(2, HandlerDirectory.build(rows, CREATED).size());
    }

    @Test public void emptyNullAndUnassignedInputGiveNoHandlers() {
        assertTrue(HandlerDirectory.build(null, CREATED).isEmpty());
        assertTrue(HandlerDirectory.build(Collections.emptyList(), CREATED).isEmpty());
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("n1", IncidentStatus.NEW, null));
        rows.add(item("n2", IncidentStatus.NEW, null));
        assertTrue(HandlerDirectory.build(rows, CREATED).isEmpty());
        assertEquals(2, HandlerDirectory.unassignedCount(rows));
        assertEquals(0, HandlerDirectory.unassignedCount(null));
    }

    @Test public void groupsSpellingVariantsIntoOnePerson() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", "NORMAL", IncidentStatus.ASSIGNED, "minh  an", CREATED, CREATED + 10));
        rows.add(item("b", "NORMAL", IncidentStatus.IN_PROGRESS, " Minh An ", CREATED, CREATED + 20));
        rows.add(item("c", "NORMAL", IncidentStatus.ASSIGNED, "Lan", CREATED, CREATED + 5));
        List<HandlerDirectory.Handler> handlers = HandlerDirectory.build(rows, CREATED);
        assertEquals(2, handlers.size());
        HandlerDirectory.Handler minh = HandlerDirectory.find(handlers, "minh an");
        assertNotNull(minh);
        assertEquals(2, minh.total());
        // Display name is the spelling used most recently, with spaces collapsed.
        assertEquals("Minh An", minh.displayName());
        assertEquals(CREATED + 20, minh.lastUpdatedAtMillis());
        assertNull(HandlerDirectory.find(handlers, "nobody"));
        assertNull(HandlerDirectory.find(null, "minh an"));
    }

    @Test public void oneHandlerWithEveryStatusIsCountedPerStatus() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", IncidentStatus.ASSIGNED, "Minh"));
        rows.add(item("b", IncidentStatus.ASSIGNED, "Minh"));
        rows.add(item("c", IncidentStatus.IN_PROGRESS, "Minh"));
        rows.add(item("d", IncidentStatus.COMPLETED, "Minh"));
        rows.add(item("e", IncidentStatus.CLOSED, "Minh"));
        rows.add(item("f", IncidentStatus.CLOSED, "Minh"));
        HandlerDirectory.Handler minh = HandlerDirectory.build(rows, CREATED).get(0);
        assertEquals(6, minh.total());
        assertEquals(0, minh.created());
        assertEquals(2, minh.assigned());
        assertEquals(1, minh.inProgress());
        assertEquals(1, minh.completed());
        assertEquals(2, minh.closed());
        assertEquals(3, minh.finished());
        // Holding = everything that is not Đã đóng.
        assertEquals(4, minh.holding());
    }

    @Test public void overdueFollowsPriorityDeadlines() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("urgent", "URGENT", IncidentStatus.ASSIGNED, "Minh", CREATED, CREATED + 1));
        rows.add(item("normal", "NORMAL", IncidentStatus.IN_PROGRESS, "Minh", CREATED, CREATED + 1));
        rows.add(item("low", "LOW", IncidentStatus.ASSIGNED, "Minh", CREATED, CREATED + 1));
        assertEquals(0, HandlerDirectory.build(rows, CREATED + 3 * HOUR).get(0).overdue());
        assertEquals(1, HandlerDirectory.build(rows, CREATED + 5 * HOUR).get(0).overdue());   // 4h
        assertEquals(1, HandlerDirectory.build(rows, CREATED + 71 * HOUR).get(0).overdue());
        assertEquals(2, HandlerDirectory.build(rows, CREATED + 73 * HOUR).get(0).overdue());  // 72h
        assertEquals(2, HandlerDirectory.build(rows, CREATED + 167 * HOUR).get(0).overdue());
        assertEquals(3, HandlerDirectory.build(rows, CREATED + 169 * HOUR).get(0).overdue()); // 168h
    }

    @Test public void closedAndCompletedWorkIsNeverOverdue() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("closed", "URGENT", IncidentStatus.CLOSED, "Minh", CREATED, CREATED + 1));
        rows.add(item("done", "URGENT", IncidentStatus.COMPLETED, "Minh", CREATED, CREATED + 1));
        HandlerDirectory.Handler minh = HandlerDirectory.build(rows, CREATED + 500 * HOUR).get(0);
        assertEquals(0, minh.overdue());
        assertEquals(1, minh.holding()); // the completed one is not closed yet
    }

    @Test public void averageHoldingAgeUsesOnlyHeldIncidents() {
        long now = CREATED + 10 * HOUR;
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", "NORMAL", IncidentStatus.ASSIGNED, "Minh", CREATED, CREATED + 1));            // 10h
        rows.add(item("b", "NORMAL", IncidentStatus.IN_PROGRESS, "Minh", CREATED + 6 * HOUR, CREATED + 7 * HOUR)); // 4h
        rows.add(item("c", "NORMAL", IncidentStatus.CLOSED, "Minh", CREATED, CREATED + 1));              // ignored
        rows.add(item("d", "NORMAL", IncidentStatus.CLOSED, "Lan", CREATED, CREATED + 1));
        List<HandlerDirectory.Handler> handlers = HandlerDirectory.build(rows, now);
        assertEquals(7 * HOUR, HandlerDirectory.find(handlers, "minh").averageHoldingAgeMillis());
        assertEquals(-1, HandlerDirectory.find(handlers, "lan").averageHoldingAgeMillis());
    }

    @Test public void sortsByOverdueThenHoldingThenName() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        long now = CREATED + 100 * HOUR;
        // Ba: 1 overdue (URGENT) + 0 other. An: 0 overdue, 3 holding (LOW). Cuc and Binh: 1 holding.
        rows.add(item("ba", "URGENT", IncidentStatus.ASSIGNED, "Ba", CREATED, CREATED + 1));
        rows.add(item("an1", "LOW", IncidentStatus.ASSIGNED, "An", now, now + 1));
        rows.add(item("an2", "LOW", IncidentStatus.ASSIGNED, "An", now, now + 1));
        rows.add(item("an3", "LOW", IncidentStatus.IN_PROGRESS, "An", now, now + 1));
        rows.add(item("cuc", "LOW", IncidentStatus.ASSIGNED, "Cúc", now, now + 1));
        rows.add(item("binh", "LOW", IncidentStatus.ASSIGNED, "Bình", now, now + 1));
        List<HandlerDirectory.Handler> handlers = HandlerDirectory.build(rows, now);
        assertEquals("Ba", handlers.get(0).displayName());
        assertEquals("An", handlers.get(1).displayName());
        assertEquals("Bình", handlers.get(2).displayName());
        assertEquals("Cúc", handlers.get(3).displayName());
    }

    @Test public void keepsAHundredAndTwentyCharacterName() {
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < 120; i++) name.append(i % 2 == 0 ? 'A' : 'b');
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("long", IncidentStatus.ASSIGNED, name.toString()));
        HandlerDirectory.Handler handler = HandlerDirectory.build(rows, CREATED).get(0);
        assertEquals(120, handler.displayName().length());
        assertEquals(name.toString(), handler.displayName());
        assertEquals(1, handler.total());
    }

    @Test public void filterMatchesNameIgnoringCaseAndSpaces() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("a", IncidentStatus.ASSIGNED, "Nguyễn Văn An"));
        rows.add(item("b", IncidentStatus.ASSIGNED, "Lê Thị Bình"));
        List<HandlerDirectory.Handler> handlers = HandlerDirectory.build(rows, CREATED);
        assertEquals(2, HandlerDirectory.filter(handlers, "").size());
        assertEquals(2, HandlerDirectory.filter(handlers, null).size());
        assertEquals(1, HandlerDirectory.filter(handlers, "  VĂN  ").size());
        assertEquals(0, HandlerDirectory.filter(handlers, "zzz").size());
        assertEquals(0, HandlerDirectory.filter(null, "a").size());
    }

    @Test public void incidentsOfAreSortedByEarliestDeadline() {
        List<IncidentSnapshot> rows = new ArrayList<>();
        rows.add(item("low", "LOW", IncidentStatus.ASSIGNED, "Minh", CREATED, CREATED + 1));
        rows.add(item("urgent", "URGENT", IncidentStatus.ASSIGNED, "minh", CREATED, CREATED + 1));
        rows.add(item("other", "URGENT", IncidentStatus.ASSIGNED, "Lan", CREATED, CREATED + 1));
        List<IncidentSnapshot> mine = HandlerDirectory.incidentsOf(rows, "minh");
        assertEquals(2, mine.size());
        assertEquals("urgent", mine.get(0).getId());
        assertEquals("low", mine.get(1).getId());
        assertTrue(HandlerDirectory.incidentsOf(null, "minh").isEmpty());
        assertTrue(HandlerDirectory.incidentsOf(rows, null).isEmpty());
    }
}
