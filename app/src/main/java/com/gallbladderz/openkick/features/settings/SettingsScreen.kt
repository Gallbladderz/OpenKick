/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.features.settings


import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.ui.components.OpenKickTopBarScaffold
import com.gallbladderz.openkick.core.auth.AccountIdentity
import com.gallbladderz.openkick.core.auth.AppMode
import com.gallbladderz.openkick.core.auth.OAuthManager
import com.gallbladderz.openkick.core.auth.SessionManager
import com.gallbladderz.openkick.core.datastore.AppTheme
import com.gallbladderz.openkick.core.network.api.AccountApi
import com.gallbladderz.openkick.core.ui.components.KickSignInPrompt
import com.gallbladderz.openkick.core.ui.components.KickAvatar
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import com.gallbladderz.openkick.MainViewModel

@Composable
fun SettingsRoute(
    onProfileClick: (String) -> Unit,
    onLanguageSettingsClick: () -> Unit,
    onNotificationSettingsClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onRewardsClick: () -> Unit,
    onDropsClick: () -> Unit,
    onContentSettingsClick: () -> Unit,
    onThemeSettingsClick: () -> Unit,
    onAboutAppClick: () -> Unit,
    mainViewModel: MainViewModel = koinViewModel(),
    session: SessionManager = koinInject(),
    oauth: OAuthManager = koinInject(),
    accountApi: AccountApi = koinInject()
) {
    val appTheme by mainViewModel.appTheme.collectAsStateWithLifecycle()
    val useDynamicColors by mainViewModel.useDynamicColors.collectAsStateWithLifecycle()
    val mode by session.mode.collectAsStateWithLifecycle()
    val sessionGeneration by session.sessionGeneration.collectAsStateWithLifecycle()
    val cachedAccount = remember(mode, sessionGeneration) {
        if (mode == AppMode.AUTHENTICATED) session.cachedAccount() else null
    }
    var account by remember(mode, sessionGeneration) { mutableStateOf(cachedAccount) }
    var accountLoading by remember(mode, sessionGeneration) {
        mutableStateOf(mode == AppMode.AUTHENTICATED && cachedAccount == null)
    }
    var accountLoadFailed by remember(mode, sessionGeneration) { mutableStateOf(false) }
    var refreshAccount by remember { mutableIntStateOf(0) }
    var authError by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(mode, sessionGeneration, refreshAccount) {
        accountLoadFailed = false
        if (mode == AppMode.AUTHENTICATED) {
            session.cachedAccount()?.let {
                account = it
                accountLoading = false
                return@LaunchedEffect
            }
            account = null
            accountLoading = true
            try {
                val loaded = accountApi.currentUser().toIdentity()
                if (session.mode.value == AppMode.AUTHENTICATED &&
                    session.sessionGeneration.value == sessionGeneration
                ) {
                    account = loaded
                    accountLoadFailed = loaded == null
                    loaded?.let { session.cacheAccount(it, sessionGeneration) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                accountLoadFailed = true
            } finally {
                accountLoading = false
            }
        } else {
            accountLoading = false
        }
    }

    KickSignInPrompt(
        onContinue = { runCatching { oauth.beginLogin() }.onFailure { authError = R.string.sign_in_error } }
    ) { requestSignIn ->
        SettingsScreen(
            mode = mode,
            account = account,
            accountLoading = accountLoading,
            accountLoadFailed = accountLoadFailed,
            appTheme = appTheme,
            useDynamicColors = useDynamicColors,
            onLanguageSettingsClick = onLanguageSettingsClick,
            onNotificationSettingsClick = onNotificationSettingsClick,
            onDownloadsClick = onDownloadsClick,
            onRewardsClick = onRewardsClick,
            onDropsClick = onDropsClick,
            onContentSettingsClick = onContentSettingsClick,
            onThemeSettingsClick = onThemeSettingsClick,
            onAboutAppClick = onAboutAppClick,
            onProfileClick = onProfileClick,
            onRetryAccount = { refreshAccount++ },
            onSignIn = requestSignIn,
            onSignOut = { runCatching { session.signOut() }.onFailure { authError = R.string.sign_out_error } }
        )
    }

    authError?.let { message ->
        AlertDialog(
            onDismissRequest = { authError = null },
            title = { Text(stringResource(R.string.auth_error)) },
            text = { Text(stringResource(message)) },
            confirmButton = {
                TextButton(onClick = {
                    authError = null
                }) { Text(stringResource(R.string.done_desc)) }
            }
        )
    }
}

@Composable
fun SettingsScreen(
    mode: AppMode,
    account: AccountIdentity?,
    accountLoading: Boolean,
    accountLoadFailed: Boolean,
    appTheme: AppTheme,
    useDynamicColors: Boolean,
    onLanguageSettingsClick: () -> Unit,
    onNotificationSettingsClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onRewardsClick: () -> Unit,
    onDropsClick: () -> Unit,
    onContentSettingsClick: () -> Unit,
    onThemeSettingsClick: () -> Unit,
    onAboutAppClick: () -> Unit,
    onProfileClick: (String) -> Unit,
    onRetryAccount: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {

    OpenKickTopBarScaffold(title = stringResource(R.string.settings_tab)) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingsAccountCard(
                    mode = mode,
                    account = account,
                    loading = accountLoading,
                    loadFailed = accountLoadFailed,
                    onProfileClick = onProfileClick,
                    onRetry = onRetryAccount,
                    onSignIn = onSignIn,
                    onSignOut = onSignOut
                )
            }
            if (mode == AppMode.AUTHENTICATED) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsQuickTile(
                            title = stringResource(R.string.settings_rewards_tile),
                            subtitle = stringResource(R.string.settings_rewards_tile_hint),
                            icon = Icons.Rounded.CardGiftcard,
                            onClick = onRewardsClick,
                            modifier = Modifier.weight(1f)
                        )
                        SettingsQuickTile(
                            title = stringResource(R.string.settings_drops_tile),
                            subtitle = stringResource(R.string.settings_drops_tile_hint),
                            icon = Icons.Rounded.EmojiEvents,
                            onClick = onDropsClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            item {
                SettingsGroup(stringResource(R.string.settings_personalization)) {
                    SettingsListItem(
                        headline = stringResource(R.string.theme_settings),
                        supporting = settingsThemeLabel(appTheme, useDynamicColors),
                        icon = Icons.Rounded.Palette,
                        onClick = onThemeSettingsClick
                    )
                    SettingsDivider()
                    SettingsListItem(
                        headline = stringResource(R.string.content_settings_title),
                        supporting = stringResource(R.string.content_settings_desc),
                        icon = Icons.Rounded.Visibility,
                        onClick = onContentSettingsClick
                    )
                    SettingsDivider()
                    SettingsListItem(
                        headline = stringResource(R.string.language_and_region),
                        supporting = interfaceLanguageLabel(),
                        icon = Icons.Rounded.Language,
                        onClick = onLanguageSettingsClick
                    )
                }
            }
            item {
                SettingsGroup(stringResource(R.string.application_title)) {
                    SettingsListItem(
                        headline = stringResource(R.string.downloads),
                        supporting = stringResource(R.string.settings_downloads_hint),
                        icon = Icons.Rounded.Download,
                        onClick = onDownloadsClick
                    )
                    SettingsDivider()
                    SettingsListItem(
                        headline = stringResource(R.string.notifications),
                        supporting = stringResource(R.string.notifications_settings_desc),
                        icon = Icons.Rounded.Notifications,
                        onClick = onNotificationSettingsClick
                    )
                    SettingsDivider()
                    SettingsListItem(
                        headline = stringResource(R.string.about_app),
                        supporting = null,
                        icon = Icons.Rounded.Info,
                        onClick = onAboutAppClick
                    )
                }
            }
        }
    }
}

@Composable
private fun settingsThemeLabel(appTheme: AppTheme, useDynamicColors: Boolean): String {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && useDynamicColors) {
        val base = when (appTheme) {
            AppTheme.LIGHT, AppTheme.CATPPUCCIN_LATTE -> R.string.light
            AppTheme.DARK, AppTheme.CATPPUCCIN_FRAPPE, AppTheme.CATPPUCCIN_MACCHIATO,
            AppTheme.CATPPUCCIN_MOCHA -> R.string.dark
            AppTheme.SYSTEM -> R.string.system_default
        }
        return stringResource(R.string.material_you_with_base, stringResource(base))
    }

    return stringResource(when (appTheme) {
        AppTheme.SYSTEM -> R.string.system_default
        AppTheme.LIGHT -> R.string.light
        AppTheme.DARK -> R.string.dark
        AppTheme.CATPPUCCIN_LATTE -> R.string.theme_catppuccin_latte
        AppTheme.CATPPUCCIN_FRAPPE -> R.string.theme_catppuccin_frappe
        AppTheme.CATPPUCCIN_MACCHIATO -> R.string.theme_catppuccin_macchiato
        AppTheme.CATPPUCCIN_MOCHA -> R.string.theme_catppuccin_mocha
    })
}

@Composable
private fun SettingsAccountCard(
    mode: AppMode,
    account: AccountIdentity?,
    loading: Boolean,
    loadFailed: Boolean,
    onProfileClick: (String) -> Unit,
    onRetry: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f))
    ) {
        if (mode == AppMode.AUTHENTICATED) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f)
                        .clickable(enabled = account != null || loadFailed, role = Role.Button) {
                            if (account != null) onProfileClick(account.profileSlug) else onRetry()
                        }
                        .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (account?.avatarUrl?.isNotBlank() == true) {
                        KickAvatar(avatarUrl = account.avatarUrl, streamerName = account.username, size = 52.dp)
                    } else {
                        Icon(
                            Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            tint = colors.onSurfaceVariant
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            account?.username ?: stringResource(R.string.settings_account),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                loading -> stringResource(R.string.settings_account_loading)
                                loadFailed -> stringResource(R.string.settings_account_retry)
                                else -> stringResource(R.string.settings_view_profile)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onSignOut,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = colors.errorContainer.copy(alpha = 0.35f),
                        contentColor = colors.error
                    )
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.sign_out))
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onSignIn).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIcon(Icons.AutoMirrored.Rounded.Login, accented = true)
                Text(
                    stringResource(R.string.sign_in),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                SettingsChevron()
            }
        }
    }
}

@Composable
private fun SettingsQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsIcon(icon, accented = true)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Text(
            title,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surfaceContainer,
            contentColor = colors.onSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.3f))
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    )
}

@Composable
private fun SettingsListItem(
    headline: String,
    supporting: String?,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIcon(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                headline,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface
            )
            if (supporting != null) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        SettingsChevron()
    }
}

@Composable
private fun SettingsIcon(icon: ImageVector, accented: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(36.dp).background(
            color = if (accented) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainerHigh,
            shape = RoundedCornerShape(10.dp)
        ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (accented) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsChevron() {
    Icon(
        Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.size(20.dp)
    )
}
