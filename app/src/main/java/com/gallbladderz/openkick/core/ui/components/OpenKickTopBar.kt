/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gallbladderz.openkick.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenKickTopBarScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { OpenKickTopBar(title, titleColor, scrollBehavior, onBack, actions) },
        content = content
    )
}

@Composable
internal fun openKickSearchFieldColors(): TextFieldColors {
    val colors = MaterialTheme.colorScheme
    val fill = colors.distinctSurface(colors.surfaceContainerHigh, 0.08f)
    val invisibleOutline = colors.surface.copy(alpha = 0f)
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = fill,
        unfocusedContainerColor = fill,
        focusedBorderColor = invisibleOutline,
        unfocusedBorderColor = invisibleOutline
    )
}

private fun ColorScheme.distinctSurface(role: Color, contrast: Float): Color {
    val visibleColor = if (role.isSpecified) role.compositeOver(surface) else surface
    return if (visibleColor.toArgb() == surface.toArgb()) {
        lerp(surface, onSurface, contrast)
    } else visibleColor
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenKickTopBar(
    title: String,
    titleColor: Color,
    scrollBehavior: TopAppBarScrollBehavior,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val appBarColors = TopAppBarDefaults.topAppBarColors(
        containerColor = colors.surface,
        scrolledContainerColor = colors.surface,
        titleContentColor = titleColor,
        navigationIconContentColor = colors.onSurface,
        actionIconContentColor = colors.onSurfaceVariant
    )
    val dividerAlpha by animateFloatAsState(
        targetValue = if (scrollBehavior.state.overlappedFraction > 0.01f) 0.25f else 0f,
        label = "Top app bar divider"
    )
    Box {
        TopAppBar(
            title = {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_button))
                    }
                }
            },
            actions = actions,
            windowInsets = TopAppBarDefaults.windowInsets,
            colors = appBarColors,
            scrollBehavior = scrollBehavior
        )
        HorizontalDivider(
            modifier = Modifier.align(Alignment.BottomCenter),
            thickness = 1.dp,
            color = colors.outlineVariant.copy(alpha = dividerAlpha)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenKickOverlayTopBar(
    title: String?,
    onBack: () -> Unit,
    onArtwork: Boolean,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val transparent = colors.surface.copy(alpha = 0f)
    TopAppBar(
        title = {
            if (title != null) {
                Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            OpenKickOverlayIconButton(
                Icons.AutoMirrored.Rounded.ArrowBack,
                stringResource(R.string.back_button),
                onClick = onBack,
                onArtwork = onArtwork
            )
        },
        actions = actions,
        windowInsets = TopAppBarDefaults.windowInsets,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = transparent,
            scrolledContainerColor = transparent,
            titleContentColor = colors.onSurface,
            navigationIconContentColor = colors.onSurface,
            actionIconContentColor = colors.onSurfaceVariant
        )
    )
}

@Composable
internal fun OpenKickOverlayIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    onArtwork: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val buttonSurface = colors.distinctSurface(colors.surfaceContainerHigh, 0.08f)
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = buttonSurface.copy(alpha = if (onArtwork) 0.6f else 0f),
            contentColor = colors.onSurface
        )
    ) { Icon(icon, description) }
}
