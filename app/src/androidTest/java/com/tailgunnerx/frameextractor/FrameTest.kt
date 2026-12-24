package com.tailgunnerx.frameextractor

import android.content.ContentUris
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.exifinterface.media.ExifInterface
import androidx.test.filters.SdkSuppress
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FrameTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun phoneSettingsAreReachableAndPersist() {
        compose.onNodeWithText("Open Video").assertIsDisplayed()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Save frames per video").performScrollTo().assertIsOff()
        compose.onNodeWithText("Preserve original timestamp").performScrollTo().assertIsOff()
        compose.onNodeWithText("Show FPS +/- buttons").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("Close").performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Show FPS +/- buttons").performScrollTo().assertIsOff().performClick()
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun repeatedExportsPreserveCaptureDateAndBothFiles() {
        val context = compose.activity
        val resolver = context.contentResolver
        val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val folder = "FrameTest_" + System.nanoTime()
        val options = ExportOptions(folder = folder, captureTime = 946684800123L)
        val selection = MediaStore.Images.Media.RELATIVE_PATH + " = ?"
        val args = arrayOf("Pictures/FrameExtractor/$folder/")
        try {
            repeat(2) { saveFrame(context, bitmap, "frame.png", options) }
            val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_MODIFIED)
            checkNotNull(resolver.query(images, columns, selection, args, null)).use { rows ->
                assertEquals(2, rows.count)
                while (rows.moveToNext()) {
                    assertTrue(rows.getLong(1) > 946684800L)
                    val uri = ContentUris.withAppendedId(images, rows.getLong(0))
                    checkNotNull(resolver.openInputStream(uri)).use {
                        val exif = ExifInterface(it)
                        assertEquals("2000:01:01 00:00:00", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
                    }
                }
            }
        } finally {
            resolver.delete(images, selection, args)
            bitmap.recycle()
        }
    }
}
