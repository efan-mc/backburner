package com.efang.tonightsreel.service;

import com.efang.tonightsreel.core.InvalidExportException;
import com.efang.tonightsreel.exception.UploadsBusyException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertThrows;

// No Spring, bad zip fails before repositories are used so they can be null
class UploadServiceTest {

    private static final byte[] NOT_A_ZIP = "not a zip".getBytes();

    @Test
    void uploadIsTurnedAwayWhenNoPermitIsFree() {
        UploadService uploads = new UploadService(null, null, null, null, 0);

        assertThrows(UploadsBusyException.class, () -> uploads.create(new ByteArrayInputStream(NOT_A_ZIP)));
    }

    // A leaked permit would lock uploads after a few bad zips
    @Test
    void failedUploadGivesItsPermitBack() {
        UploadService uploads = new UploadService(null, null, null, null, 1);

        assertThrows(InvalidExportException.class, () -> uploads.create(new ByteArrayInputStream(NOT_A_ZIP)));
        assertThrows(InvalidExportException.class, () -> uploads.create(new ByteArrayInputStream(NOT_A_ZIP)));
    }
}
