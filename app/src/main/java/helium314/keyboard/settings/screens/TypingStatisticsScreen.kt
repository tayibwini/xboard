// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.coretypinglearning.TypingStatistics
import helium314.keyboard.latin.R
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.PreferenceGroup
import helium314.keyboard.settings.preferences.PreferenceGroupItem
import kotlinx.coroutines.delay

@Composable
fun TypingStatisticsScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var isRunning by remember { mutableStateOf(TypingStatistics.isRunning(ctx)) }
    var hasData by remember { mutableStateOf(TypingStatistics.hasData(ctx)) }
    var report by remember { mutableStateOf(TypingStatistics.getReport(ctx)) }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    fun update() {
        isRunning = TypingStatistics.isRunning(ctx)
        hasData = TypingStatistics.hasData(ctx)
        report = TypingStatistics.getReport(ctx)
    }
    LaunchedEffect(Unit) {
        // numbers change while the screen is open
        while (true) {
            delay(2000)
            update()
        }
    }
    fun switch(on: Boolean) {
        if (!on) TypingStatistics.stop(ctx)
        else if (hasData) showRestartDialog = true
        else TypingStatistics.start(ctx)
        update()
    }
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.xboard_statistics),
        settings = emptyList(),
    ) {
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) { innerPadding ->
            Column(Modifier.verticalScroll(rememberScrollState()).then(Modifier.padding(innerPadding))) {
                PreferenceGroup {
                    PreferenceGroupItem(isFirst = true, isLast = !hasData) {
                        Preference(
                            name = stringResource(R.string.xboard_statistics_record),
                            description = stringResource(R.string.xboard_statistics_record_summary),
                            onClick = { switch(!isRunning) }
                        ) { Switch(checked = isRunning, onCheckedChange = { switch(it) }) }
                    }
                    if (hasData) {
                        PreferenceGroupItem {
                            Preference(
                                name = stringResource(R.string.xboard_statistics_share),
                                description = stringResource(R.string.xboard_statistics_share_summary),
                                onClick = {
                                    val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_TEXT, TypingStatistics.getReport(ctx))
                                    try {
                                        ctx.startActivity(Intent.createChooser(intent, null))
                                    } catch (_: ActivityNotFoundException) { }
                                }
                            )
                        }
                        PreferenceGroupItem(isLast = true) {
                            Preference(
                                name = stringResource(R.string.xboard_statistics_delete),
                                onClick = { showDeleteDialog = true }
                            )
                        }
                    }
                }
                if (hasData)
                    SelectionContainer {
                        Text(
                            text = report,
                            modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
            }
        }
    }
    if (showRestartDialog)
        ConfirmationDialog(
            onDismissRequest = { showRestartDialog = false },
            onConfirmed = { TypingStatistics.start(ctx); update() },
            content = { Text(stringResource(R.string.xboard_statistics_restart_message)) }
        )
    if (showDeleteDialog)
        ConfirmationDialog(
            onDismissRequest = { showDeleteDialog = false },
            onConfirmed = { TypingStatistics.delete(ctx); update() },
            content = { Text(stringResource(R.string.xboard_statistics_delete_message)) }
        )
}
