package dev.davidhua.anishelf

import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VidHubLinksTest {
    private class RecordingContext(base: Context) : ContextWrapper(base) {
        val intents = mutableListOf<Intent>()
        override fun startActivity(intent: Intent) {
            intents.add(Intent(intent))
        }
    }

    @Test fun copiesTheExactTitleAndOpensTheInstalledApp() {
        val context = RecordingContext(RuntimeEnvironment.getApplication())
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage("com.oumi.utility.media.hub")
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.oumi.utility.media.hub"
                name = "com.oumi.utility.media.hub.MainActivity"
            }
        }
        shadowOf(context.packageManager).addResolveInfoForIntent(launcher, info)
        val uri = Uri.Builder().scheme("vidhub").authority("search")
            .appendQueryParameter("keyword", "光死去的夏天 & 夏").build()
        assertTrue(openVidHub(context, uri))
        val intent = context.intents.single()
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertEquals("com.oumi.utility.media.hub", intent.component?.packageName)
        val clipboard = context.getSystemService(ClipboardManager::class.java)!!
        assertEquals("光死去的夏天 & 夏", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test fun missingAppOpensTheOfficialProductPage() {
        val context = RecordingContext(RuntimeEnvironment.getApplication())
        assertTrue(openVidHub(context, Uri.parse("vidhub://search?keyword=Title")))
        assertEquals(1, context.intents.size)
        assertEquals("https://okaapps.com/product/1659622164", context.intents.single().dataString)
    }
}
