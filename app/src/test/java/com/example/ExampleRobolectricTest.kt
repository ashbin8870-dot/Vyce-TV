package com.example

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
    assertEquals("VyseTV", appName)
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
}
