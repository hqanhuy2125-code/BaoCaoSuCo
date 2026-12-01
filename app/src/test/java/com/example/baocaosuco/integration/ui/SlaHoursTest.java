package com.example.baocaosuco.integration.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SlaHoursTest {
    @Test public void readsTheHoursFromTheIncidentModel() {
        assertEquals(4, SlaHours.forPriority("URGENT"));
        assertEquals(72, SlaHours.forPriority("NORMAL"));
        assertEquals(168, SlaHours.forPriority("LOW"));
    }

    @Test public void unknownPriorityIsReportedAsMinusOne() {
        assertEquals(-1, SlaHours.forPriority("HIGH"));
        assertEquals(-1, SlaHours.forPriority(null));
    }
}
