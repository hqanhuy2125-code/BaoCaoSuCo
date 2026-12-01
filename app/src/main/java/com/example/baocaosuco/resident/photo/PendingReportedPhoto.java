package com.example.baocaosuco.resident.photo;

import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/** Private, non-cache copy of a prepared JPEG tied to one account and report attempt. */
public final class PendingReportedPhoto {
    private final AtomicFile file;
    final String owner;
    final String incidentId;

    public PendingReportedPhoto(Context context, String owner, String incidentId) {
        this.owner = owner;
        this.incidentId = UUID.fromString(incidentId).toString();
        File dir = new File(context.getNoBackupFilesDir(), "reported-photo-" + Uri.encode(owner));
        file = new AtomicFile(new File(dir, this.incidentId + ".jpg"));
    }

    public void stage(Context context, Uri prepared) throws IOException {
        FileOutputStream output = null;
        try (InputStream input = context.getContentResolver().openInputStream(prepared)) {
            if (input == null) throw new IOException("Missing prepared photo");
            byte[] jpeg = readJpeg(input);
            output = file.startWrite();
            output.write(jpeg);
            file.finishWrite(output);
        } catch (IOException | SecurityException failure) {
            if (output != null) file.failWrite(output);
            throw new IOException("Could not keep prepared photo", failure);
        }
    }

    byte[] read() throws IOException {
        try (InputStream input = file.openRead()) {
            return readJpeg(input);
        }
    }

    public void delete() { file.delete(); }

    private static byte[] readJpeg(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > IncidentEvidenceRequestPolicy.MAX_JPEG_BYTES) {
                throw new IOException("Prepared photo exceeds upload limit");
            }
            output.write(buffer, 0, read);
        }
        byte[] jpeg = output.toByteArray();
        if (!IncidentEvidenceRequestPolicy.validJpeg(jpeg)) throw new IOException("Invalid prepared JPEG");
        return jpeg;
    }
}
