// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import helium314.keyboard.latin.R
import helium314.keyboard.latin.permissions.PermissionsUtil
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.PreferenceGroup
import helium314.keyboard.settings.preferences.PreferenceGroupItem
import helium314.keyboard.xboard.LogRecorder
import kotlinx.coroutines.delay

@Composable
fun RecordLogScreen(
    onClickBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var isRunning by remember { mutableStateOf(LogRecorder.isRunning(ctx)) }
    var size by remember { mutableLongStateOf(LogRecorder.getSize(ctx)) }
    var lastLines by remember { mutableStateOf(LogRecorder.getLastLines(ctx)) }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    fun update() {
        isRunning = LogRecorder.isRunning(ctx)
        size = LogRecorder.getSize(ctx)
        lastLines = LogRecorder.getLastLines(ctx)
    }
    fun start() {
        LogRecorder.start(ctx)
        update()
    }
    // recording also works without the notification
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(ctx, R.string.record_log_no_notification, Toast.LENGTH_LONG).show()
        start()
    }
    fun startWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && !PermissionsUtil.checkAllPermissionsGranted(ctx, Manifest.permission.POST_NOTIFICATIONS))
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else start()
    }
    LaunchedEffect(Unit) {
        // may be stopped in the notification while the screen is open
        while (true) {
            delay(1000)
            update()
        }
    }
    fun switch(on: Boolean) {
        if (!on) {
            LogRecorder.stop(ctx)
            update()
        } else if (size > 0) showRestartDialog = true
        else startWithPermission()
    }
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.record_log),
        settings = emptyList(),
    ) {
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) { innerPadding ->
            Column(Modifier.verticalScroll(rememberScrollState()).then(Modifier.padding(innerPadding))) {
                PreferenceGroup {
                    PreferenceGroupItem(isFirst = true, isLast = size == 0L) {
                        Preference(
                            name = stringResource(R.string.record_log),
                            description = stringResource(R.string.record_log_details),
                            onClick = { switch(!isRunning) }
                        ) { Switch(checked = isRunning, onCheckedChange = { switch(it) }) }
                    }
                    if (size > 0) {
                        PreferenceGroupItem {
                            Preference(
                                name = stringResource(R.string.xboard_statistics_share),
                                description = "xboard-log.txt, " + Formatter.formatShortFileSize(ctx, size),
                                onClick = { shareLog(ctx) }
                            )
                        }
                        PreferenceGroupItem(isLast = true) {
                            Preference(
                                name = stringResource(R.string.record_log_delete),
                                onClick = { showDeleteDialog = true }
                            )
                        }
                    }
                }
                if (size > 0)
                    Text(
                        text = lastLines,
                        modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
            }
        }
    }
    if (showRestartDialog)
        ConfirmationDialog(
            onDismissRequest = { showRestartDialog = false },
            onConfirmed = { startWithPermission() },
            content = { Text(stringResource(R.string.record_log_restart_message)) }
        )
    if (showDeleteDialog)
        ConfirmationDialog(
            onDismissRequest = { showDeleteDialog = false },
            onConfirmed = { LogRecorder.delete(ctx); update() },
            content = { Text(stringResource(R.string.record_log_delete_message)) }
        )
}

private fun shareLog(ctx: Context) {
    try {
        val file = LogRecorder.createFileForSharing(ctx)
        val uri = FileProvider.getUriForFile(ctx, ctx.getString(R.string.clipboard_provider_authority), file)
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri(null, uri) // necessary for the permission when using the chooser
        ctx.startActivity(Intent.createChooser(intent, null))
    } catch (e: Exception) {
        Toast.makeText(ctx, e.toString(), Toast.LENGTH_LONG).show()
    }
}
