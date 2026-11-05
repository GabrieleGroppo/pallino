package com.gabriele.pallino

import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareBookmarkIntentTest {
    @Test fun shareSheetResolvesTextSharesToTheQuickBookmarkActivity() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(context.packageName)
        val activities = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(listOf(ShareBookmarkActivity::class.java.name), activities.map { it.activityInfo.name })
    }

    @Test fun browserSubjectStyledTextAndClipDataAreReadWithoutOpeningStreams() {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, android.text.SpannableString("https://example.org"))
            .putExtra(Intent.EXTRA_SUBJECT, "A page")
        assertEquals("A page", sharedBookmarkIn(intent)!!.title)
        assertEquals("https://example.org", sharedBookmarkIn(intent)!!.url)
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.clipData = ClipData.newPlainText("link", "https://other.org")
        assertEquals("https://other.org", sharedBookmarkIn(intent)!!.url)
        assertNull(sharedBookmarkIn(Intent(Intent.ACTION_VIEW).setData(android.net.Uri.parse("https://example.org"))))
        assertNull(sharedBookmarkIn(Intent(Intent.ACTION_SEND).setType("image/png")))
        assertEquals("", sharedBookmarkIn(Intent(Intent.ACTION_SEND).setType("text/plain"))!!.url)
    }
}
