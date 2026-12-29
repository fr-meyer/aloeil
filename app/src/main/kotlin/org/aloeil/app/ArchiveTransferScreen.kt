package org.aloeil.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.aloeil.app.data.ArchiveCodec
import org.aloeil.app.data.ArchiveMaterializationLimitException
import org.aloeil.app.data.ArchivePreview
import org.aloeil.app.data.BoundedArchiveBuffer
import org.aloeil.app.data.ReadingRepository
import java.io.InputStream

private enum class TransferStep {
    CHOOSE, EXPORT, EXPORT_DONE, IMPORT, IMPORT_PREVIEW, IMPORT_DONE,
}

private const val MAX_ARCHIVE_FILE_BYTES = 16 * 1024 * 1024 + 64

internal fun archiveErrorMessage(error: Throwable, fallback: Int): Int =
    if (error is ArchiveMaterializationLimitException) R.string.archive_capacity_error else fallback

/** Production disposal effect; transfer owners retain their buffers until completion. */
@Composable
internal fun ArchiveBufferCleanup(
    bytes: ByteArray?,
    importOwner: ArchiveImportJob = archiveImportJob,
    exportOwner: ArchiveExportJob = archiveExportJob,
) {
    val currentBytes = rememberUpdatedState(bytes)
    DisposableEffect(importOwner, exportOwner) {
        onDispose {
            currentBytes.value?.let { buffer ->
                if (!importOwner.owns(buffer)) exportOwner.scrubUnlessOwned(buffer)
            }
        }
    }
}

/** The Android document picker lets the user choose a destination; Aloeil has no upload permission. */
@Composable
internal fun ArchiveTransferScreen(repository: ReadingRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(TransferStep.CHOOSE) }
    var pendingExportUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingImportUri by rememberSaveable { mutableStateOf<String?>(null) }
    var activeExportId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeImportId by rememberSaveable { mutableStateOf<String?>(null) }
    val archiveWriteState by archiveExportJob.state.collectAsState()
    val archiveImportState by archiveImportJob.state.collectAsState()
    var passphrase by remember { mutableStateOf("") }
    var archiveBytes by remember { mutableStateOf<ByteArray?>(null) }
    var preview by remember { mutableStateOf<ArchivePreview?>(null) }
    var restoredCount by rememberSaveable { mutableStateOf(0) }
    var busy by remember { mutableStateOf(activeExportId != null || activeImportId != null) }
    var error by remember { mutableStateOf<Int?>(null) }

    BlockSystemBackWhenUnsafe(busy)

    // Never save the passphrase or archive bytes in Activity saved state.
    // A recreated picker result keeps only the chosen URI and asks for the secret again.
    ArchiveBufferCleanup(archiveBytes)
    LaunchedEffect(step, archiveBytes, activeImportId) {
        if (step == TransferStep.IMPORT_PREVIEW && archiveBytes == null && activeImportId == null) {
            preview = null
            passphrase = ""
            error = R.string.archive_reenter_passphrase
            step = TransferStep.IMPORT
        }
    }

    // The writer owns the encrypted bytes. Its application scope outlives this
    // screen, while the saved job ID lets a recreated screen show the final result.
    LaunchedEffect(activeExportId, archiveWriteState) {
        val id = activeExportId ?: return@LaunchedEffect
        // The collected snapshot can lag behind start(); the owner is authoritative.
        when (val state = archiveExportJob.state.value) {
            is ArchiveWriteState.Writing -> if (state.id == id) busy = true
            is ArchiveWriteState.Finished -> if (state.id == id) {
                activeExportId = null
                busy = false
                if (state.saved) step = TransferStep.EXPORT_DONE
                else {
                    error = R.string.archive_write_error
                    step = TransferStep.EXPORT
                }
            }
            else -> {
                activeExportId = null
                busy = false
                error = R.string.archive_write_interrupted
                step = TransferStep.EXPORT
            }
        }
    }

    LaunchedEffect(activeImportId, archiveImportState) {
        val id = activeImportId ?: return@LaunchedEffect
        // Idle is an interruption only when the process-owned job is actually Idle.
        when (val state = archiveImportJob.state.value) {
            is ArchiveImportState.Importing -> if (state.id == id) busy = true
            is ArchiveImportState.Finished -> if (state.id == id) {
                busy = false
                if (state.success) {
                    restoredCount = state.added ?: 0
                    step = TransferStep.IMPORT_DONE
                } else {
                    error = if (state.capacityExceeded) R.string.archive_capacity_error
                        else R.string.archive_restore_error
                    step = TransferStep.IMPORT
                }
                activeImportId = null
            }
            else -> {
                busy = false
                error = R.string.archive_import_interrupted
                step = TransferStep.IMPORT
                activeImportId = null
            }
        }
    }

    fun editPassphrase(route: TransferStep, input: String) {
        if (busy || step != route) return
        if (input.length > ArchiveCodec.MAX_PASSPHRASE_LENGTH) {
            // A rejected paste must never leave the previous masked secret usable.
            passphrase = ""
            error = R.string.archive_passphrase_long
        } else {
            passphrase = input
            error = null
        }
    }

    fun writeArchive(uri: Uri, bytes: ByteArray) {
        busy = true
        error = null
        activeExportId = runCatching {
            archiveExportJob.start(context, uri, bytes)
        }.getOrElse {
            bytes.fill(0)
            busy = false
            error = R.string.archive_write_error
            step = TransferStep.EXPORT
            null
        }
    }

    fun previewArchive(uri: Uri) {
        busy = true
        error = null
        val secret = passphrase.toCharArray()
        scope.launch {
            val result = try {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(uri)?.use(::readArchive)
                            ?: throw IllegalStateException("Cannot open archive")
                        try {
                            bytes to repository.previewArchive(bytes, secret)
                        } catch (error: Exception) {
                            bytes.fill(0)
                            throw error
                        }
                    }
                }
            } finally {
                secret.fill('\u0000')
            }
            busy = false
            result.onSuccess { (bytes, counts) ->
                archiveBytes?.fill(0)
                archiveBytes = bytes
                preview = counts
                step = TransferStep.IMPORT_PREVIEW
            }.onFailure {
                passphrase = ""
                error = archiveErrorMessage(it, R.string.archive_read_error)
                step = TransferStep.IMPORT
            }
        }
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val bytes = archiveBytes
        archiveBytes = null
        when {
            uri == null -> {
                bytes?.fill(0)
                pendingExportUri = null
                step = TransferStep.EXPORT
            }
            bytes == null -> {
                pendingExportUri = uri.toString()
                passphrase = ""
                error = R.string.archive_reenter_passphrase
                step = TransferStep.EXPORT
            }
            else -> {
                pendingExportUri = null
                writeArchive(uri, bytes)
            }
        }
    }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        when {
            uri == null -> {
                pendingImportUri = null
                passphrase = ""
                step = TransferStep.IMPORT
            }
            passphrase.isEmpty() -> {
                pendingImportUri = uri.toString()
                error = R.string.archive_reenter_passphrase
                step = TransferStep.IMPORT
            }
            else -> {
                pendingImportUri = null
                previewArchive(uri)
            }
        }
    }

    fun prepareExport() {
        if (busy || step != TransferStep.EXPORT || error == R.string.archive_passphrase_long) return
        if (passphrase.length < ArchiveCodec.MIN_PASSPHRASE_LENGTH) {
            error = R.string.archive_passphrase_short
            return
        }
        busy = true
        error = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val secret = passphrase.toCharArray()
                    try {
                        repository.exportArchive(secret)
                    } finally {
                        secret.fill('\u0000')
                    }
                }
            }
            busy = false
            result.onSuccess { bytes ->
                val selected = pendingExportUri
                passphrase = ""
                if (selected == null) {
                    archiveBytes = bytes
                    createDocument.launch("aloeil-backup.aloeil")
                } else {
                    pendingExportUri = null
                    writeArchive(Uri.parse(selected), bytes)
                }
            }.onFailure { error = archiveErrorMessage(it, R.string.archive_export_error) }
        }
    }

    fun restore() {
        if (busy || step != TransferStep.IMPORT_PREVIEW || passphrase.isEmpty()) return
        val bytes = archiveBytes ?: return
        val secret = passphrase.toCharArray()
        archiveBytes = null
        passphrase = ""
        preview = null
        busy = true
        error = null
        activeImportId = runCatching {
            archiveImportJob.start(bytes, secret, repository::importArchive)
        }.getOrElse {
            bytes.fill(0)
            secret.fill('\u0000')
            busy = false
            error = R.string.archive_restore_error
            step = TransferStep.IMPORT
            null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (step) {
            TransferStep.CHOOSE -> {
                TransferHeading(R.string.archive_title)
                Text(stringResource(R.string.archive_intro))
                TransferButton(R.string.archive_create, busy) {
                    error = null
                    step = TransferStep.EXPORT
                }
                TransferSecondary(R.string.archive_restore, busy) {
                    error = null
                    step = TransferStep.IMPORT
                }
                TransferSecondary(R.string.back, busy, onBack)
            }
            TransferStep.EXPORT -> {
                TransferHeading(R.string.archive_create)
                Text(stringResource(R.string.archive_export_explain))
                PassphraseField(passphrase, enabled = !busy) { input ->
                    editPassphrase(TransferStep.EXPORT, input)
                }
                TransferButton(
                    if (pendingExportUri == null) R.string.archive_choose_destination
                    else R.string.archive_write_selected_file,
                    busy || error == R.string.archive_passphrase_long,
                ) { prepareExport() }
                TransferSecondary(R.string.back, busy) {
                    passphrase = ""
                    pendingExportUri = null
                    step = TransferStep.CHOOSE
                }
            }
            TransferStep.EXPORT_DONE -> {
                TransferHeading(R.string.archive_export_done)
                Text(stringResource(R.string.archive_export_done_body))
                TransferButton(R.string.archive_done, busy, onBack)
            }
            TransferStep.IMPORT -> {
                TransferHeading(R.string.archive_restore)
                Text(stringResource(R.string.archive_import_explain))
                PassphraseField(passphrase, enabled = !busy) { input ->
                    editPassphrase(TransferStep.IMPORT, input)
                }
                TransferButton(
                    if (pendingImportUri == null) R.string.archive_choose_file
                    else R.string.archive_review_selected_file,
                    busy || passphrase.isEmpty(),
                ) {
                    if (busy || step != TransferStep.IMPORT || passphrase.isEmpty()) return@TransferButton
                    val selected = pendingImportUri
                    if (selected == null) openDocument.launch(arrayOf("application/octet-stream"))
                    else {
                        pendingImportUri = null
                        previewArchive(Uri.parse(selected))
                    }
                }
                TransferSecondary(R.string.back, busy) {
                    passphrase = ""
                    pendingImportUri = null
                    step = TransferStep.CHOOSE
                }
            }
            TransferStep.IMPORT_PREVIEW -> {
                TransferHeading(R.string.archive_review)
                val counts = preview
                if (counts != null) {
                    val readings = pluralStringResource(
                        R.plurals.archive_reading_count,
                        counts.readingCount,
                        counts.readingCount,
                    )
                    val sittings = pluralStringResource(
                        R.plurals.archive_sitting_count,
                        counts.sittingCount,
                        counts.sittingCount,
                    )
                    Text(stringResource(R.string.archive_contents, readings, sittings))
                    if (counts.deletedCount > 0) {
                        Text(pluralStringResource(
                            R.plurals.archive_deleted_markers,
                            counts.deletedCount,
                            counts.deletedCount,
                        ))
                    }
                }
                Text(stringResource(
                    if (activeImportId == null) R.string.archive_restore_explain
                    else R.string.archive_importing,
                ))
                TransferButton(R.string.archive_confirm_restore, busy || passphrase.isEmpty()) { restore() }
                TransferSecondary(R.string.back, busy) {
                    archiveBytes?.fill(0)
                    archiveBytes = null
                    preview = null
                    passphrase = ""
                    step = TransferStep.IMPORT
                }
            }
            TransferStep.IMPORT_DONE -> {
                TransferHeading(R.string.archive_restore_done)
                Text(pluralStringResource(
                    R.plurals.archive_added,
                    restoredCount,
                    restoredCount,
                ))
                TransferButton(R.string.archive_done, busy, onBack)
            }
        }
        error?.let { ArchiveErrorFeedback(it) }
    }
}

@Composable
internal fun ArchiveErrorFeedback(message: Int) {
    Text(
        stringResource(message),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun TransferHeading(id: Int) {
    Text(
        stringResource(id),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
}

@Composable
private fun PassphraseField(value: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        label = { Text(stringResource(R.string.archive_passphrase)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().moveFocusOnTab(),
    )
}

@Composable
private fun TransferButton(id: Int, busy: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(id))
    }
}

@Composable
private fun TransferSecondary(id: Int, busy: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(stringResource(id)) }
}

internal fun readArchive(input: InputStream): ByteArray {
    val output = BoundedArchiveBuffer(MAX_ARCHIVE_FILE_BYTES)
    val chunk = ByteArray(8192)
    try {
        while (true) {
            val count = input.read(chunk)
            if (count < 0) break
            output.write(chunk, 0, count)
        }
        return output.toByteArray()
    } finally {
        output.wipe()
    }
}
