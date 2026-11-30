/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.LocaleList
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.gallbladderz.openkick.core.auth.AccountIdentity
import com.gallbladderz.openkick.core.auth.AppMode
import com.gallbladderz.openkick.core.datastore.AppAccent
import com.gallbladderz.openkick.core.datastore.AppTheme
import com.gallbladderz.openkick.core.ui.theme.OpenKickTheme
import com.gallbladderz.openkick.core.ui.theme.getAccentColor
import com.gallbladderz.openkick.features.settings.SettingsScreen
import com.gallbladderz.openkick.features.settings.ThemeSettingsScreen
import com.gallbladderz.openkick.features.settings.readableAppearanceForeground
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test
    fun profileAndTilesKeepTheirActionsAndGuestAvailability() {
        val mode = mutableStateOf(AppMode.AUTHENTICATED)
        val locale = mutableStateOf(Locale.forLanguageTag("ru"))
        val account = AccountIdentity("Settings fixture", "", "settings-fixture")
        var action: String? = null
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    val configuration = Configuration(LocalConfiguration.current).apply {
                        setLocales(LocaleList(locale.value))
                    }
                    CompositionLocalProvider(LocalConfiguration provides configuration) {
                        OpenKickTheme(appTheme = AppTheme.CATPPUCCIN_LATTE) {
                            SettingsScreen(
                                mode = mode.value,
                                account = account.takeIf { mode.value == AppMode.AUTHENTICATED },
                                accountLoading = false,
                                accountLoadFailed = false,
                                appTheme = AppTheme.CATPPUCCIN_LATTE,
                                useDynamicColors = false,
                                onLanguageSettingsClick = {},
                                onNotificationSettingsClick = {},
                                onDownloadsClick = {},
                                onRewardsClick = { action = "rewards" },
                                onDropsClick = { action = "drops" },
                                onContentSettingsClick = {},
                                onThemeSettingsClick = { action = "theme" },
                                onAboutAppClick = {},
                                onProfileClick = { action = it },
                                onRetryAccount = {},
                                onSignIn = { action = "sign in" },
                                onSignOut = { mode.value = AppMode.AUTONOMOUS }
                            )
                        }
                    }
                }
            }

            val profile = awaitLabel(account.username)
            val rewards = context.getString(R.string.settings_rewards_tile)
            val drops = context.getString(R.string.settings_drops_tile)
            val rewardsTile = awaitLabel(context.getString(R.string.settings_rewards_tile_hint))
            val dropsTile = awaitLabel(context.getString(R.string.settings_drops_tile_hint))
            assertEquals(bounds(rewardsTile).top, bounds(dropsTile).top)
            assertTrue(bounds(profile).top < bounds(rewardsTile).top)

            click(profile)
            scenario.onActivity { assertEquals(account.profileSlug, action) }
            click(rewardsTile)
            scenario.onActivity { assertEquals("rewards", action) }
            click(dropsTile)
            scenario.onActivity { assertEquals("drops", action) }
            click(awaitLabel(context.getString(R.string.theme_settings)))
            scenario.onActivity { assertEquals("theme", action) }

            awaitLabel(context.getString(R.string.russian_lang))
            scenario.onActivity { locale.value = Locale.ENGLISH }
            awaitLabel(context.getString(R.string.english_lang))
            val russian = context.getString(R.string.russian_lang)
            assertTrue(visibleNodes().none { matches(it, russian) })

            click(awaitLabel(context.getString(R.string.sign_out)))
            val signIn = awaitLabel(context.getString(R.string.sign_in))
            assertTrue(visibleNodes().none { matches(it, rewards) || matches(it, drops) })
            click(signIn)
            scenario.onActivity { assertEquals("sign in", action) }
        }
    }

    @Test
    fun appearanceSelectsThemesAndKeepsLightAccentsReadable() {
        val theme = mutableStateOf(AppTheme.LIGHT)
        val accent = mutableStateOf(AppAccent.BLUE)
        val dynamic = mutableStateOf(false)
        lateinit var scheme: ColorScheme
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    OpenKickTheme(appTheme = theme.value, appAccent = accent.value, useDynamicColors = dynamic.value) {
                        val current = MaterialTheme.colorScheme
                        SideEffect { scheme = current }
                        ThemeSettingsScreen(
                            appTheme = theme.value,
                            appAccent = accent.value,
                            onUpdateAccent = { accent.value = it },
                            useDynamicColors = dynamic.value,
                            onUpdateTheme = { theme.value = it },
                            onUpdateDynamicColors = { dynamic.value = it },
                            onBackClick = {}
                        )
                    }
                }
            }

            val light = awaitLabel(context.getString(R.string.light))
            assertTrue(generateSequence(light) { it.parent }.any { it.isSelected || it.isChecked })
            scenario.onActivity {
                val foreground = scheme.readableAppearanceForeground(scheme.onPrimary, scheme.primary)
                assertTrue(ColorUtils.calculateContrast(foreground.toArgb(), scheme.primary.toArgb()) >= 4.5)
            }

            click(awaitLabel(context.getString(R.string.theme_latte)))
            click(awaitLabel(context.getString(R.string.accent_yellow)))
            awaitLabel(context.getString(R.string.accent_color))
            scenario.onActivity {
                assertEquals(AppTheme.CATPPUCCIN_LATTE, theme.value)
                assertEquals(AppAccent.YELLOW, accent.value)
                for (choice in AppAccent.entries) {
                    val swatch = getAccentColor(choice, AppTheme.CATPPUCCIN_LATTE)
                    val foreground = scheme.readableAppearanceForeground(scheme.onPrimary, swatch)
                    assertTrue(choice.name, ColorUtils.calculateContrast(foreground.toArgb(), swatch.toArgb()) >= 4.5)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val materialYou = context.getString(R.string.use_material_you)
                click(awaitLabel(materialYou))
                scenario.onActivity { assertTrue(dynamic.value) }
                click(awaitLabel(materialYou))
            }
            click(awaitLabel(context.getString(R.string.dark)))
            scenario.onActivity { assertEquals(AppTheme.DARK, theme.value) }
        }
    }

    private fun matches(node: AccessibilityNodeInfo, label: String): Boolean =
        node.text?.contains(label) == true || node.contentDescription?.toString() == label

    private fun awaitLabel(label: String): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            visibleNodes().firstOrNull { matches(it, label) }?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("Visible label missing: $label")
    }

    private fun visibleNodes(): Sequence<AccessibilityNodeInfo> =
        nodes(instrumentation.uiAutomation.rootInActiveWindow).filter { it.isVisibleToUser }

    private fun nodes(node: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> = sequence {
        if (node == null) return@sequence
        yield(node)
        for (index in 0 until node.childCount) yieldAll(nodes(node.getChild(index)))
    }

    private fun bounds(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen)

    private fun click(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.first { it.isClickable }
        assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }
}
