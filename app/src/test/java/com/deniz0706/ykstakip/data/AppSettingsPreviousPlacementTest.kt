package com.deniz0706.ykstakip.data

import android.app.Application
import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AppSettingsPreviousPlacementTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Before
    fun clearSettings() {
        context.getSharedPreferences("yks_takip_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun previousPlacementDefaultsToFalseForExistingUsers() {
        assertFalse(AppSettings.getPreviouslyPlaced(context))
    }

    @Test
    fun previousPlacementChoicePersists() {
        AppSettings.setPreviouslyPlaced(context, true)
        assertTrue(AppSettings.getPreviouslyPlaced(context))

        AppSettings.setPreviouslyPlaced(context, false)
        assertFalse(AppSettings.getPreviouslyPlaced(context))
    }
}
