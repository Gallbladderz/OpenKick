/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.settings

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gallbladderz.openkick.MainViewModel
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.datastore.AppAccent
import com.gallbladderz.openkick.core.datastore.AppTheme
import com.gallbladderz.openkick.core.ui.components.OpenKickTopBarScaffold
import com.gallbladderz.openkick.core.ui.theme.catppuccinPaletteFor
import com.gallbladderz.openkick.core.ui.theme.getAccentColor
import org.koin.androidx.compose.koinViewModel

@Composable
fun ThemeSettingsRoute(
    onBackClick: () -> Unit,
    mainViewModel: MainViewModel = koinViewModel()
) {
    val appTheme by mainViewModel.appTheme.collectAsStateWithLifecycle()
    val appAccent by mainViewModel.appAccent.collectAsStateWithLifecycle()
    val useDynamicColors by mainViewModel.useDynamicColors.collectAsStateWithLifecycle()

    ThemeSettingsScreen(
        appTheme = appTheme,
        appAccent = appAccent,
        onUpdateAccent = { mainViewModel.updateAppAccent(it) },
        useDynamicColors = useDynamicColors,
        onUpdateTheme = { mainViewModel.updateAppTheme(it) },
        onUpdateDynamicColors = { mainViewModel.updateUseDynamicColors(it) },
        onBackClick = onBackClick
    )
}

@Composable
fun ThemeSettingsScreen(
    appTheme: AppTheme,
    appAccent: AppAccent,
    onUpdateAccent: (AppAccent) -> Unit,
    useDynamicColors: Boolean,
    onUpdateTheme: (AppTheme) -> Unit,
    onUpdateDynamicColors: (Boolean) -> Unit,
    onBackClick: () -> Unit
) {
    val supportsDynamicColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    OpenKickTopBarScaffold(
        title = stringResource(R.string.theme_settings),
        onBack = onBackClick
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AppearanceSection(R.string.base_theme) {
                    BaseThemeOptions(appTheme, onUpdateTheme)
                }
            }
            item {
                AppearanceSection(R.string.theme_catppuccin) {
                    CatppuccinOptions(
                        appTheme = appTheme,
                        accent = appAccent,
                        enabled = !(supportsDynamicColors && useDynamicColors),
                        onSelectTheme = onUpdateTheme,
                        onSelectAccent = onUpdateAccent
                    )
                }
            }
            if (supportsDynamicColors) {
                item {
                    AppearanceSection(R.string.dynamic_colors) {
                        DynamicColorsOption(useDynamicColors, onUpdateDynamicColors)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceSection(@StringRes title: Int, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Text(
            stringResource(title),
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.readableAppearanceForeground(colors.primary, colors.surface)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surfaceContainer,
            contentColor = colors.onSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f))
        ) {
            Box(Modifier.padding(14.dp)) { content() }
        }
    }
}

@Composable
private fun BaseThemeOptions(selectedTheme: AppTheme, onSelect: (AppTheme) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val selectedForeground = colors.readableAppearanceForeground(colors.onPrimary, colors.primary)
    val options = listOf(
        Triple(AppTheme.SYSTEM, R.string.system_default, Icons.Rounded.BrightnessAuto),
        Triple(AppTheme.LIGHT, R.string.light, Icons.Rounded.LightMode),
        Triple(AppTheme.DARK, R.string.dark, Icons.Rounded.DarkMode)
    )
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (theme, label, icon) ->
            val selected = selectedTheme == theme
            Surface(
                modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(theme) }),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (selected) selectedForeground else colors.onSurfaceVariant
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private val catppuccinThemes = listOf(
    AppTheme.CATPPUCCIN_LATTE to R.string.theme_latte,
    AppTheme.CATPPUCCIN_FRAPPE to R.string.theme_frappe,
    AppTheme.CATPPUCCIN_MACCHIATO to R.string.theme_macchiato,
    AppTheme.CATPPUCCIN_MOCHA to R.string.theme_mocha
)

@Composable
private fun CatppuccinOptions(
    appTheme: AppTheme,
    accent: AppAccent,
    enabled: Boolean,
    onSelectTheme: (AppTheme) -> Unit,
    onSelectAccent: (AppAccent) -> Unit
) {
    val catppuccinSelected = catppuccinThemes.any { it.first == appTheme }
    var lastPalette by remember { mutableStateOf(AppTheme.CATPPUCCIN_MOCHA) }
    if (catppuccinSelected) SideEffect { lastPalette = appTheme }

    Column {
        Column(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            catppuccinThemes.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (theme, label) ->
                        PaletteTile(
                            theme = theme,
                            label = label,
                            accent = accent,
                            selected = appTheme == theme,
                            enabled = enabled,
                            onClick = { onSelectTheme(theme) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = catppuccinSelected,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            AccentOptions(
                theme = if (catppuccinSelected) appTheme else lastPalette,
                selected = accent,
                enabled = enabled && catppuccinSelected,
                onSelect = onSelectAccent
            )
        }
    }
}

@Composable
private fun PaletteTile(
    theme: AppTheme,
    @StringRes label: Int,
    accent: AppAccent,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val labelColor = colors.readableAppearanceForeground(
        if (enabled) colors.onSurface else colors.onSurfaceVariant,
        colors.surfaceContainerHigh
    )
    Surface(
        modifier = modifier.clip(shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = colors.surfaceContainerHigh,
        contentColor = labelColor,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null
    ) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.fillMaxWidth().height(32.dp)
                    .background(catppuccinPaletteFor(theme).Base, RoundedCornerShape(7.dp))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(Modifier.size(14.dp).background(getAccentColor(accent, theme), CircleShape))
            }
            Text(
                stringResource(label),
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentOptions(
    theme: AppTheme,
    selected: AppAccent,
    enabled: Boolean,
    onSelect: (AppAccent) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accentText = colors.readableAppearanceForeground(colors.primary, colors.surfaceContainer)
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.accent_color),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                stringResource(selected.label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = accentText,
                textAlign = TextAlign.End
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            maxItemsInEachRow = 7,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AppAccent.entries.forEach { accent ->
                val isSelected = accent == selected
                val fill = getAccentColor(accent, theme)
                val label = stringResource(accent.label)
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                        .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(accent) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(Modifier.size(42.dp).border(1.5.dp, accentText, CircleShape))
                    }
                    Box(Modifier.size(36.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
                        if (isSelected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.readableAppearanceForeground(colors.onPrimary, fill),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicColorsOption(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(36.dp).background(colors.surfaceContainerHigh, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.use_material_you),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                stringResource(R.string.extracts_colors_wallpaper),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.readableAppearanceForeground(colors.onPrimary, colors.primary),
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.onSurfaceVariant,
                uncheckedTrackColor = colors.surfaceContainerHighest,
                uncheckedBorderColor = colors.outline
            )
        )
    }
}

private val AppAccent.label: Int
    get() = when (this) {
        AppAccent.ROSEWATER -> R.string.accent_rosewater
        AppAccent.FLAMINGO -> R.string.accent_flamingo
        AppAccent.PINK -> R.string.accent_pink
        AppAccent.MAUVE -> R.string.accent_mauve
        AppAccent.RED -> R.string.accent_red
        AppAccent.MAROON -> R.string.accent_maroon
        AppAccent.PEACH -> R.string.accent_peach
        AppAccent.YELLOW -> R.string.accent_yellow
        AppAccent.GREEN -> R.string.accent_green
        AppAccent.TEAL -> R.string.accent_teal
        AppAccent.SKY -> R.string.accent_sky
        AppAccent.SAPPHIRE -> R.string.accent_sapphire
        AppAccent.BLUE -> R.string.accent_blue
        AppAccent.LAVENDER -> R.string.accent_lavender
    }

internal fun ColorScheme.readableAppearanceForeground(preferred: Color, background: Color): Color {
    val visibleBackground = background.compositeOver(surface)
    val backgroundLuminance = visibleBackground.luminance()
    fun contrast(color: Color): Float {
        val luminance = color.compositeOver(visibleBackground).luminance()
        return (maxOf(luminance, backgroundLuminance) + 0.05f) / (minOf(luminance, backgroundLuminance) + 0.05f)
    }

    return if (contrast(preferred) >= 4.5f) preferred else {
        listOf(preferred, onSurface, inverseOnSurface, inverseSurface, onBackground, surface)
            .maxByOrNull(::contrast) ?: preferred
    }
}
