package org.aloeil.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.aloeil.app.data.CsvExport
import org.aloeil.app.data.Reading
import org.aloeil.app.data.ReadingRepository
import org.aloeil.app.data.Sitting

/** CSV is plain text. The user reviews its scope before choosing a file or recipient. */
@Composable
internal fun CsvExportScreen(repository: ReadingRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<Pair<List<Reading>, List<Sitting>>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var pendingSaveUri by rememberSaveable { mutableStateOf<String?>(null) }
    var activeSaveId by rememberSaveable { mutableStateOf<String?>(null) }
    val saveState by csvSaveJob.state.collectAsState()
    var busy by remember { mutableStateOf(pendingSaveUri != null || activeSaveId != null) }
    var error by remember { mutableStateOf<Int?>(null) }
    // Keep only the non-sensitive message resource ID, never CSV contents, in saved state.
    var result by rememberSaveable { mutableStateOf<Int?>(null) }
    var hasShareFile by remember { mutableStateOf(false) }
    val cacheChanges by CsvShareCache.changes.collectAsState()

    BlockSystemBackWhenUnsafe(busy)

    LaunchedEffect(Unit) {
        runCatching {
            withContext(Dispatchers.IO) {
                val (readings, sittings) = repository.currentFactsSnapshot()
                // Preview and output share the chronological/ID order; sort off Main once.
                readings.sortedWith(CsvExport.readingOrder) to sittings
            }
        }.onSuccess {
            snapshot = it
        }.onFailure {
            if (it is CancellationException) throw it
            if (pendingSaveUri != null) {
                pendingSaveUri = null
                if (activeSaveId == null) busy = false
            }
            loadFailed = true
        }
    }

    LaunchedEffect(cacheChanges) {
        runCatching {
            withContext(Dispatchers.IO) {
                CsvShareCache.cleanupExpired(context)
                if (CsvShareCache.hasFiles(context)) CsvShareCache.ensureScheduled(context)
                CsvShareCache.hasFiles(context)
            }
        }.onSuccess { hasShareFile = it }
            .onFailure {
                if (it is CancellationException) throw it
                // Keep the clear action available even when cleanup or scheduling fails.
                hasShareFile = true
                error = R.string.csv_cache_error
            }
    }

    // Save the destination, job ID and non-sensitive feedback across Activity recreation. The
    // process-owned job writes the loaded snapshot exactly once.
    LaunchedEffect(pendingSaveUri, snapshot != null) {
        val selected = pendingSaveUri ?: return@LaunchedEffect
        val data = snapshot ?: return@LaunchedEffect
        pendingSaveUri = null
        busy = true
        error = null
        activeSaveId = runCatching {
            csvSaveJob.start(context, Uri.parse(selected), data.first, data.second)
        }.getOrElse {
            busy = false
            error = R.string.csv_write_error
            null
        }
    }

    LaunchedEffect(activeSaveId, saveState) {
        val id = activeSaveId ?: return@LaunchedEffect
        // Collection may still expose the pre-start Idle snapshot in this frame.
        // start() publishes synchronously; consult the owner before reporting interruption.
        when (val state = csvSaveJob.state.value) {
            is CsvSaveState.Writing -> if (state.id == id) busy = true
            is CsvSaveState.Finished -> if (state.id == id) {
                activeSaveId = null
                busy = false
                if (state.saved) {
                    error = null
                    result = R.string.csv_saved
                } else {
                    result = null
                    error = R.string.csv_write_error
                }
            }
            else -> {
                activeSaveId = null
                busy = false
                error = R.string.csv_write_interrupted
            }
        }
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(CsvExport.mimeType),
    ) { uri ->
        // A recreated screen may finish reloading before the picker returns.
        // With no snapshot forthcoming, a late result must not lock Back or cleanup.
        if (loadFailed || busy || uri == null) return@rememberLauncherForActivityResult
        result = null
        error = null
        pendingSaveUri = uri.toString()
        busy = true
    }

    fun share() {
        val data = snapshot ?: return
        busy = true
        error = null
        result = null
        scope.launch {
            try {
                val opened = prepareAndOpenCsvShare(
                    write = { CsvShareCache.writeShare(context, data.first, data.second) },
                    remove = { CsvShareCache.remove(context, it) },
                    open = { file ->
                        val uri = FileProvider.getUriForFile(
                            context, "org.aloeil.app.fileprovider", file,
                        )
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = CsvExport.mimeType
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newRawUri("", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(
                            send, context.getString(R.string.csv_choose_recipient),
                        ))
                    },
                )
                if (opened) {
                    hasShareFile = true
                    result = R.string.csv_chooser_opened
                } else {
                    error = R.string.csv_share_error
                }
            } finally {
                busy = false
            }
        }
    }

    Text(stringResource(R.string.csv_title), modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium)
    Text(stringResource(R.string.csv_disclosure))
    val data = snapshot
    if (data == null) {
        if (loadFailed) {
            Text(stringResource(R.string.csv_load_error), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        } else {
            Text(stringResource(R.string.loading))
        }
    } else {
        Text(pluralStringResource(
            R.plurals.csv_count,
            data.first.size,
            data.first.size,
        ))
        Text(stringResource(R.string.csv_fields))
        if (data.first.isNotEmpty()) {
            Text(stringResource(R.string.csv_sample_title))
            data.first.take(3).forEach { reading ->
                Text(eyeLabel(reading.eye) + ": " +
                    readingLabel(reading.value, reading.rangeState))
            }
        }
        Text(stringResource(R.string.csv_backup_reminder))
    }
    // A previous share can still be removed if the current reading list fails to load.
    if (data != null || hasShareFile) Text(stringResource(R.string.csv_cache_disclosure))
    if (data != null) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    result = null
                    error = null
                    createDocument.launch(CsvExport.fileName)
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.csv_save)) }
            OutlinedButton(
                onClick = ::share,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.csv_share)) }
        }
    }
    if (hasShareFile) {
        OutlinedButton(
            onClick = {
                busy = true
                scope.launch {
                    val cleared = runCatching {
                        withContext(Dispatchers.IO) {
                            CsvShareCache.clearAll(context)
                        }
                    }.isSuccess
                    busy = false
                    if (cleared) {
                        hasShareFile = false
                        error = null
                        result = R.string.csv_cache_cleared
                    } else {
                        error = R.string.csv_cache_error
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.csv_clear_cache)) }
    }
    OutlinedButton(
        onClick = onBack,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(stringResource(R.string.back)) }
    error?.let {
        Text(stringResource(it), color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
    }
    result?.let {
        Text(stringResource(it), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}
