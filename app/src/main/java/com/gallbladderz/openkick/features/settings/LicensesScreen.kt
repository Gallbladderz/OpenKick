/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.features.settings


import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.ui.components.OpenKickTopBarScaffold
import com.mikepenz.aboutlibraries.ui.compose.LibrariesContainer

@Composable
fun LicensesRoute(
    onBackClick: () -> Unit
) {
    LicensesScreen(onBackClick = onBackClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(
    onBackClick: () -> Unit
) {
    OpenKickTopBarScaffold(
        title = stringResource(R.string.open_source_licenses),
        onBack = onBackClick
    ) { paddingValues ->
        LibrariesContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        )
    }
}
