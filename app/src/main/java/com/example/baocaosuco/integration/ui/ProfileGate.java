package com.example.baocaosuco.integration.ui;

/**
 * What a main screen does with the result of reading the signed-in profile. Pure decision, no
 * Firebase: a wrong or missing role still goes back to the start screen as before; only a
 * failed read (network, timeout) keeps the user on the screen with a retry.
 */
public final class ProfileGate {
    public enum Outcome { OK, REDIRECT, RETRY }

    private ProfileGate() { }

    /** The read succeeded: the profile must exist and carry the role this screen is for. */
    public static Outcome afterRead(boolean profilePresent, String role, String expectedRole) {
        if (!profilePresent || role == null || !role.equals(expectedRole)) return Outcome.REDIRECT;
        return Outcome.OK;
    }

    /** The read itself failed: do not leave the screen, let the user try again. */
    public static Outcome afterError() {
        return Outcome.RETRY;
    }
}
