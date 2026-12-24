package com.tailgunnerx.frameextractor

import org.junit.Assert.*
import org.junit.Test

class ExportOptionsTest {
    @Test fun defaultsDoNotCreateFoldersOrBackdateFrames() {
        val defaults = ExportOptions()
        assertNull(defaults.folder)
        assertNull(defaults.tree)
        assertNull(defaults.captureTime)
    }

    @Test fun datesUseUtcAndRespectOffsets() {
        assertEquals(946684800123L, parseCaptureTime("20000101T000000.123Z"))
        assertEquals(946684800000L, parseCaptureTime("2000-01-01T02:00:00+02:00"))
        assertEquals(946684800000L, parseCaptureTime("20000101T000000.000000Z"))
    }

    @Test fun invalidDatesAreUnavailable() {
        listOf(null, "", "bad", "20000231T000000Z", "19700101T000000Z").forEach {
            assertNull(parseCaptureTime(it))
        }
    }

    @Test fun folderNamesAreSafeComponents() {
        assertEquals("Video", videoFolder(".."))
        assertEquals("Video", videoFolder(null))
        assertEquals("Summer Vacation", videoFolder("Summer Vacation"))
        assertEquals("A_B", videoFolder("A/B"))
    }

    @Test fun repeatedSavesKeepExistingFiles() {
        val existing = setOf("Frame.png", "Frame (1).png")
        assertEquals("Frame (2).png", uniqueName("Frame.png", existing::contains))
    }
}
