package com.sbf.app.ui.theme

import android.content.res.Configuration
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SbfThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun screensStayWhiteWithReadableTextInBothSystemModes() {
        val schemes = arrayOfNulls<ColorScheme>(4)
        compose.setContent {
            val original = LocalConfiguration.current
            listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES).forEachIndexed { index, mode ->
                val config = Configuration(original).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
                }
                CompositionLocalProvider(LocalConfiguration provides config) {
                    listOf(false, true).forEachIndexed { dynamicIndex, dynamic ->
                        SbfTheme(dynamicColor = dynamic) {
                            val scheme = MaterialTheme.colorScheme
                            SideEffect { schemes[index * 2 + dynamicIndex] = scheme }
                        }
                    }
                }
            }
        }
        compose.runOnIdle {
            schemes.forEach { scheme ->
                assertNotNull(scheme)
                requireNotNull(scheme)
                assertEquals(Color.White, scheme.background)
                assertEquals(Color.White, scheme.surface)
                assertTrue(scheme.onBackground.luminance() <= 0.1834f)
                assertTrue(scheme.onSurface.luminance() <= 0.1834f)
            }
        }
    }
}
