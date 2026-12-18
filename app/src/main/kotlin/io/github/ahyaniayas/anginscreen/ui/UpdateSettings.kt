package io.github.ahyaniayas.anginscreen.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ahyaniayas.anginscreen.R
import io.github.ahyaniayas.anginscreen.update.GitHubUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun UpdateSettings() {
    val context = LocalContext.current
    val updater = remember(context) { GitHubUpdater(context) }
    val version = remember(updater) { updater.currentVersion }
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<GitHubUpdater.Release?>(null) }
    var downloadedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var status by rememberSaveable { mutableStateOf<Int?>(null) }

    fun openInstaller() {
        val apk = downloadedPath?.let(::File)?.takeIf { it.isFile }
        if (apk == null) {
            downloadedPath = null
            status = R.string.update_download_error
            return
        }
        try {
            context.startActivity(updater.installIntent(apk))
            status = null
        } catch (error: ActivityNotFoundException) {
            Log.w("AnginUpdate", "The APK installer is unavailable", error)
            status = R.string.update_installer_unavailable
        } catch (error: SecurityException) {
            Log.w("AnginUpdate", "The APK installer rejected the request", error)
            status = R.string.update_permission_required
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) {
            openInstaller()
        } else {
            status = R.string.update_permission_required
        }
    }

    fun requestInstallation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            try {
                permissionLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                )
                status = R.string.update_permission_required
            } catch (error: ActivityNotFoundException) {
                Log.w("AnginUpdate", "Installation permission settings are unavailable", error)
                status = R.string.update_installer_unavailable
            } catch (error: SecurityException) {
                Log.w("AnginUpdate", "Installation permission settings are restricted", error)
                status = R.string.update_installer_unavailable
            }
        } else {
            openInstaller()
        }
    }

    val available = release
    val message = when {
        busy && progress >= 0 -> stringResource(R.string.update_downloading, progress)
        busy -> stringResource(R.string.update_checking)
        status != null -> stringResource(checkNotNull(status))
        downloadedPath != null -> stringResource(R.string.update_ready)
        available != null -> stringResource(R.string.update_available, available.versionName)
        else -> null
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.update_installed_version, version),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Keep enabled = true and fixed vertical position while busy so TV D-pad focus never jumps or scrolls
        FilledTonalButton(
            modifier = Modifier.heightIn(min = 48.dp).dpadFocus(),
            onClick = {
                if (busy) return@FilledTonalButton
                if (downloadedPath != null) {
                    requestInstallation()
                } else {
                    busy = true
                    status = null
                    progress = if (available == null) -1 else 0
                    scope.launch {
                        try {
                            if (available == null) {
                                release = updater.check()
                                if (release == null) status = R.string.update_up_to_date
                            } else {
                                downloadedPath = updater.download(available) { progress = it }.absolutePath
                                requestInstallation()
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            Log.w("AnginUpdate", "Update request failed", error)
                            status = if (available == null) R.string.update_check_error else R.string.update_download_error
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                stringResource(
                    when {
                        downloadedPath != null -> R.string.update_install
                        available != null -> R.string.update_download
                        else -> R.string.update_check
                    }
                )
            )
        }
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}
