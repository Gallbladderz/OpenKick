/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.gallbladderz.openkick.features.player.components.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.datastore.ChatSettings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatSettingsSheet(
    settings: ChatSettings,
    onSettingsChange: (ChatSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.65f
    var hasSettledOpen by remember { mutableStateOf(false) }
    val confirmSheetChange: (SheetValue) -> Boolean = remember {
        { target -> target != SheetValue.Hidden || hasSettledOpen }
    }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = confirmSheetChange
    )
    LaunchedEffect(sheetState.currentValue) {
        if (sheetState.currentValue == SheetValue.Expanded) hasSettledOpen = true
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = hasSettledOpen,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = true,
            shouldDismissOnClickOutside = hasSettledOpen
        ),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim.copy(alpha = 0.32f),
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = null
    ) {
        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .navigationBarsPadding()
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 2.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .background(colors.onSurfaceVariant.copy(alpha = 0.4f), CircleShape)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.chat_settings_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.chat_settings_close),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            ChatPreview(settings, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))

            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    .nestedScroll(ChatSettingsScrollConnection)
                    .verticalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChatSettingsSection {
                    ChatTextSize(settings.textScale) { onSettingsChange(settings.copy(textScale = it)) }
                    SettingDivider()
                    ChatSettingSwitch(
                        title = stringResource(R.string.chat_use_message_name_colors),
                        checked = settings.useOfficialNameColor,
                        onCheckedChange = { onSettingsChange(settings.copy(useOfficialNameColor = it)) }
                    )
                    SettingDivider()
                    ChatSettingSwitch(
                        title = stringResource(R.string.chat_animated_emotes),
                        checked = settings.animatedEmotes,
                        onCheckedChange = { onSettingsChange(settings.copy(animatedEmotes = it)) }
                    )
                    SettingDivider()
                    ChatSettingSwitch(
                        title = stringResource(R.string.chat_seven_tv_emotes),
                        checked = settings.sevenTvEmotes,
                        onCheckedChange = { onSettingsChange(settings.copy(sevenTvEmotes = it)) }
                    )
                }

                ChatSettingsSection {
                    Text(
                        stringResource(R.string.chat_badges_section),
                        modifier = Modifier.padding(bottom = 2.dp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    ChatSettingSwitch(
                        title = stringResource(R.string.chat_global_badges),
                        description = stringResource(R.string.chat_global_badges_desc),
                        checked = settings.showGlobalBadges,
                        onCheckedChange = { onSettingsChange(settings.copy(showGlobalBadges = it)) }
                    )
                    SettingDivider()
                    ChatSettingSwitch(
                        title = stringResource(R.string.chat_channel_badges),
                        description = stringResource(R.string.chat_channel_badges_desc),
                        checked = settings.showChannelBadges,
                        onCheckedChange = { onSettingsChange(settings.copy(showChannelBadges = it)) }
                    )
                }
            }
        }
    }
}

private object ChatSettingsScrollConnection : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        Offset(0f, available.y.coerceAtMost(0f))

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(0f, available.y.coerceAtMost(0f))
}

@Composable
private fun ChatTextSize(scale: Float, onScaleChange: (Float) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.chat_text_size)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.chat_text_size_value, (scale * 100).roundToInt()),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary
        )
    }
    Slider(
        value = scale,
        onValueChange = onScaleChange,
        valueRange = 0.85f..1.3f,
        steps = 8,
        modifier = Modifier.fillMaxWidth().height(44.dp).semantics { contentDescription = label },
        colors = SliderDefaults.colors(
            thumbColor = colors.primary,
            activeTrackColor = colors.primary,
            activeTickColor = colors.onPrimary,
            inactiveTrackColor = colors.surfaceContainerHighest,
            inactiveTickColor = colors.outline
        )
    )
}

@Composable
private fun ChatSettingsSection(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainer,
        contentColor = colors.onSurface
    ) {
        Column(Modifier.padding(12.dp), content = content)
    }
}

@Composable
private fun SettingDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
}

@Composable
private fun ChatPreview(settings: ChatSettings, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val author = stringResource(R.string.chat_preview_author)
    val message = stringResource(R.string.chat_preview_message)
    val verified = stringResource(R.string.chat_preview_badge_verified)
    val subscriber = stringResource(R.string.chat_preview_badge_subscriber)
    val authorColor = if (settings.useOfficialNameColor) colors.tertiary else colors.primary
    val badgeSize = (16f * settings.textScale).sp
    val badgePlaceholder = Placeholder(badgeSize, badgeSize, PlaceholderVerticalAlign.TextCenter)
    val text = buildAnnotatedString {
        if (settings.showGlobalBadges) {
            appendInlineContent("verified", verified)
            append(" ")
        }
        if (settings.showChannelBadges) {
            appendInlineContent("subscriber", subscriber)
            append(" ")
        }
        withStyle(SpanStyle(color = authorColor, fontWeight = FontWeight.Bold)) { append(author) }
        withStyle(SpanStyle(color = colors.onSurfaceVariant)) { append(": ") }
        append(message)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface
    ) {
        Text(
            text = text,
            inlineContent = mapOf(
                "verified" to InlineTextContent(badgePlaceholder) {
                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = colors.primary)
                },
                "subscriber" to InlineTextContent(badgePlaceholder) {
                    Icon(Icons.Rounded.Stars, contentDescription = null, tint = colors.tertiary)
                }
            ),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = (14f * settings.textScale).sp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ChatSettingSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String? = null
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.scale(0.85f),
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.outline,
                uncheckedTrackColor = colors.surfaceContainerHighest,
                uncheckedBorderColor = colors.outline
            )
        )
    }
}
