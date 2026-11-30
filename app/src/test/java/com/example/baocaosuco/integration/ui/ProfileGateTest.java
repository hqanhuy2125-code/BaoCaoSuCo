package com.example.baocaosuco.integration.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ProfileGateTest {
    @Test public void matchingRoleStays() {
        assertEquals(ProfileGate.Outcome.OK, ProfileGate.afterRead(true, "RESIDENT", "RESIDENT"));
    }

    @Test public void missingProfileOrWrongRoleStillGoesBack() {
        assertEquals(ProfileGate.Outcome.REDIRECT, ProfileGate.afterRead(false, null, "RESIDENT"));
        assertEquals(ProfileGate.Outcome.REDIRECT, ProfileGate.afterRead(true, "MANAGER", "RESIDENT"));
        assertEquals(ProfileGate.Outcome.REDIRECT, ProfileGate.afterRead(true, null, "RESIDENT"));
    }

    @Test public void aFailedReadOffersARetryInsteadOfLeaving() {
        assertEquals(ProfileGate.Outcome.RETRY, ProfileGate.afterError());
    }
}
