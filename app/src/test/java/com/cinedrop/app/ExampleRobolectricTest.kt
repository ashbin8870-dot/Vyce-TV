package com.cinedrop.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CineDrop", appName)
  }

  @Test
  fun `app declares android tv leanback launcher compatibility`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pm = context.packageManager
    val leanbackIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
      addCategory(android.content.Intent.CATEGORY_LEANBACK_LAUNCHER)
      `package` = context.packageName
    }
    val matches = pm.queryIntentActivities(leanbackIntent, 0)
    org.junit.Assert.assertTrue("Expected LEANBACK_LAUNCHER activity", matches.isNotEmpty())
  }

  @Test
  fun `shared preferences store persists addons and backup roundtrip`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.cinedrop.app.data.remote.SharedPreferencesCineDropStore(context, "test_profile")
    store.saveAddons(
      listOf(
        com.cinedrop.app.data.remote.SavedStremioAddonRecord("https://a.example/manifest.json", "Addon A", true),
        com.cinedrop.app.data.remote.SavedStremioAddonRecord("https://b.example/manifest.json", "Addon B", false)
      )
    )
    store.saveSettings(com.cinedrop.app.data.remote.CineDropSettings(preferExternalPlayer = true, preferredSubtitleLang = "spa"))

    val backup = store.exportBackupJson()
    store.saveAddons(emptyList())
    val restored = store.restoreBackupJson(backup).getOrThrow()

    assertEquals(2, restored.addonsCount)
    assertEquals(2, store.loadAddons().size)
    assertEquals("spa", store.loadSettings().preferredSubtitleLang)
    org.junit.Assert.assertTrue(store.loadSettings().preferExternalPlayer)
  }
}
