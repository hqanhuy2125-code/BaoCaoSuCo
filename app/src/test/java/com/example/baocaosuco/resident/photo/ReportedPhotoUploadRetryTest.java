package com.example.baocaosuco.resident.photo;

import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class ReportedPhotoUploadRetryTest {
    private final SupabaseEvidenceClient.Evidence saved = new SupabaseEvidenceClient.Evidence(
            "evidence", "incident", SupabaseEvidenceClient.Kind.REPORTED, "owner", 256, "timestamp");

    @Test public void responseLostAfterCommitDoesNotCauseAnotherUpload() throws Exception {
        AtomicReference<SupabaseEvidenceClient.Evidence> server = new AtomicReference<>();
        assertThrows(IOException.class, () -> SupabaseEvidenceClient.reconcileReportedUpload(
                server::get, () -> {
                    server.set(saved);
                    throw new IOException("Response lost after storage commit");
                }));
        assertSame(saved, SupabaseEvidenceClient.reconcileReportedUpload(server::get,
                () -> { throw new AssertionError("Duplicate POST"); }));
    }

    @Test public void conflictRechecksWinningPhotoWithoutPostingAgain() throws Exception {
        AtomicInteger reads = new AtomicInteger();
        assertSame(saved, SupabaseEvidenceClient.reconcileReportedUpload(
                () -> reads.incrementAndGet() == 1 ? null : saved,
                () -> { throw new SupabaseEvidenceClient.GatewayFailure(SupabaseEvidenceClient.Error.CONFLICT); }));
        assertEquals(2, reads.get());
    }

    @Test public void conflictWithoutConfirmedMetadataStaysUnconfirmed() {
        SupabaseEvidenceClient.GatewayFailure failure = assertThrows(SupabaseEvidenceClient.GatewayFailure.class,
                () -> SupabaseEvidenceClient.reconcileReportedUpload(() -> null,
                        () -> { throw new SupabaseEvidenceClient.GatewayFailure(SupabaseEvidenceClient.Error.CONFLICT); }));
        assertEquals(SupabaseEvidenceClient.Error.UNCONFIRMED, failure.error);
    }

    @Test public void lookupFailureNeverPosts() {
        assertThrows(IOException.class, () -> SupabaseEvidenceClient.reconcileReportedUpload(
                () -> { throw new IOException("Gateway unavailable"); },
                () -> { throw new AssertionError("POST after failed reconciliation"); }));
    }
}
