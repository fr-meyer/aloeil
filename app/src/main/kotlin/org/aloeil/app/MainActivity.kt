package org.aloeil.app

import android.os.Bundle
import android.graphics.Color
import android.database.sqlite.SQLiteDatabaseCorruptException
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.aloeil.app.data.AndroidKeystoreReadingCipher
import org.aloeil.app.data.BackupState
import org.aloeil.app.data.DraftCheckpoint
import org.aloeil.app.data.Eye
import org.aloeil.app.data.Reading
import org.aloeil.app.data.ReadingDatabase
import org.aloeil.app.data.ReadingRepository
import org.aloeil.app.data.UnreadableLocalStoreException
import org.aloeil.app.data.Sitting
import org.aloeil.app.data.ReadingValue
import org.aloeil.app.data.ReadingValueResult
import org.aloeil.app.data.RangeState
import org.aloeil.app.data.Reason
import org.aloeil.app.data.newReadingId
import org.aloeil.app.data.restoredDraftStep

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prepareAloeilWindow()
        val appContext = applicationContext
        val repositoryResult = runCatching {
            val database = ReadingDatabase.open(appContext)
            ReadingRepository(database.readings(), AndroidKeystoreReadingCipher())
        }
        val captureState = ViewModelProvider(this)[CaptureUiState::class.java]
        setContent {
            AloeilStartup(repositoryResult, resetUnreadableStore = {
                withContext(Dispatchers.IO) {
                    resetUnreadableLocalStore(
                        deleteKey = { AndroidKeystoreReadingCipher().deleteKeyForRecovery() },
                        deleteDatabase = { ReadingDatabase.resetUnreadableStore(appContext) },
                    )
                }
                captureState.resetForRecovery()
                recreate()
            }, captureState = captureState, retryStartup = { recreate() })
        }
    }
}


/** Aloeil uses a light surface, including when the phone uses its dark theme. */
internal fun ComponentActivity.prepareAloeilWindow() {
    val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
    enableEdgeToEdge(statusBarStyle = lightBars, navigationBarStyle = lightBars)
}


/** An unknown initialization failure never establishes that local data needs deletion. */
@Composable
internal fun AloeilStartup(
    repositoryResult: Result<ReadingRepository>,
    resetUnreadableStore: suspend () -> Unit,
    captureState: CaptureUiState? = null,
    retryStartup: () -> Unit = {},
) {
    val repository = repositoryResult.getOrNull()
    if (repository != null) {
        AloeilApp(repository, resetUnreadableStore, captureState)
    } else if (repositoryResult.exceptionOrNull() is UnreadableLocalStoreException ||
        repositoryResult.exceptionOrNull() is SQLiteDatabaseCorruptException) {
        StartupRecoveryScreen(resetUnreadableStore)
    } else {
        StartupRetryScreen(retryStartup)
    }
}

@Composable
private fun StartupRetryScreen(onRetry: () -> Unit) {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Heading(R.string.startup_retry_title)
                Text(stringResource(R.string.startup_retry_body),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                Action(R.string.startup_retry, false, onRetry)
            }
        }
    }
}

@Composable
private fun StartupRecoveryScreen(resetUnreadableStore: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var confirming by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    BackHandler(enabled = confirming || busy) {
        if (!busy) confirming = false
    }
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (confirming) {
                    Heading(R.string.recovery_confirm_title)
                    Text(stringResource(R.string.recovery_confirm_body))
                    Action(R.string.recovery_confirm_reset, busy) {
                        busy = true
                        scope.launch {
                            try {
                                resetUnreadableStore()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: RecoveryResetFailure) {
                                message = if (failure.databaseDeleted) {
                                    R.string.recovery_key_cleanup_error
                                } else {
                                    R.string.recovery_reset_error
                                }
                                confirming = false
                            } catch (_: Exception) {
                                message = R.string.recovery_reset_error
                                confirming = false
                            } finally {
                                busy = false
                            }
                        }
                    }
                    Secondary(R.string.back, busy) { confirming = false }
                } else {
                    Heading(R.string.recovery_unreadable_title)
                    Text(stringResource(R.string.recovery_unreadable_body))
                    Text(stringResource(R.string.recovery_keep_backup))
                    Action(R.string.recovery_prepare_reset, busy) {
                        message = null
                        confirming = true
                    }
                }
                message?.let {
                    Text(
                        stringResource(it),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** Distinguishes a failed database reset from key cleanup after deletion. */
internal class RecoveryResetFailure(val databaseDeleted: Boolean, cause: Exception) :
    Exception(cause)

/** Keep the key if deleting the database fails. A key cleanup failure after
 * successful deletion is reported separately so the UI never implies no data changed.
 */
internal fun resetUnreadableLocalStore(deleteKey: () -> Unit, deleteDatabase: () -> Unit) {
    try {
        deleteDatabase()
    } catch (failure: Exception) {
        throw RecoveryResetFailure(databaseDeleted = false, cause = failure)
    }
    try {
        deleteKey()
    } catch (failure: Exception) {
        throw RecoveryResetFailure(databaseDeleted = true, cause = failure)
    }
}

/** Explicit in-app Back owns navigation while a draft or write is active. */
@Composable
internal fun BlockSystemBackWhenUnsafe(enabled: Boolean) {
    BackHandler(enabled = enabled) { }
}

/** Normal coroutine cancellation is never presented as a failed database mutation. */
internal suspend fun <T> captureMutationResult(operation: suspend () -> T): Result<T> = try {
    Result.success(operation())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}

internal enum class Step {
    LOADING, START, EYE, VALUE, NOTE, REVIEW, SAVED,
    CORRECT_CHOICE, CORRECT_EYE, CORRECT_VALUE, CORRECT_NOTE,
    CORRECT_REVIEW_EYE, CORRECT_REVIEW_VALUE, CORRECT_REVIEW_NOTE, CORRECT_SAVED, UNDO_DONE,
    FINISH, FINISHED, DELETE_CONFIRM, DELETED, HISTORY, HISTORY_READING, CSV_EXPORT, ARCHIVE,
    RECOVERY, RECOVERY_CONFIRM, STARTUP_RETRY,
}

/** Retains current capture input through Activity recreation without saving plaintext in Bundle. */
internal class CaptureUiState : ViewModel() {
    // Configuration changes dispose the composition, not this owner. Mutation results
    // and the busy guard must survive together; no plaintext is put into saved state.
    val mutationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val stepState = mutableStateOf(Step.LOADING)
    val deleteReturnStepState = mutableStateOf(Step.SAVED)
    val sittingIdState = mutableStateOf("")
    val readingIdState = mutableStateOf("")
    val eyeState = mutableStateOf<Eye?>(null)
    val valueState = mutableStateOf("")
    val rangeStateState = mutableStateOf<RangeState?>(null)
    val noteState = mutableStateOf("")
    val noteRejectedState = mutableStateOf(false)
    val savedState = mutableStateOf<Reading?>(null)
    val selectedSittingState = mutableStateOf<Sitting?>(null)
    val fromHistoryState = mutableStateOf(false)
    val historyReturnToFinishedState = mutableStateOf(false)
    val captureSittingIdState = mutableStateOf("")
    val hasOpenSittingState = mutableStateOf(false)
    val busyState = mutableStateOf(false)
    val messageState = mutableStateOf<Int?>(null)
    val valueErrorState = mutableStateOf<Int?>(null)
    val startupAttemptState = mutableStateOf(0)
    var initialized = false

    fun launchMutation(operation: suspend () -> Unit) = mutationScope.launch {
        try {
            operation()
        } finally {
            busyState.value = false
        }
    }

    fun resetForRecovery() {
        initialized = false
        stepState.value = Step.LOADING
        deleteReturnStepState.value = Step.SAVED
        sittingIdState.value = ""
        readingIdState.value = ""
        eyeState.value = null
        valueState.value = ""
        rangeStateState.value = null
        noteState.value = ""
        noteRejectedState.value = false
        savedState.value = null
        selectedSittingState.value = null
        fromHistoryState.value = false
        historyReturnToFinishedState.value = false
        captureSittingIdState.value = ""
        hasOpenSittingState.value = false
        busyState.value = false
        messageState.value = null
        valueErrorState.value = null
        startupAttemptState.value = 0
    }

    /** Only manually created composition-owned states use this disposal path. */
    fun disposeEphemeral() {
        mutationScope.cancel()
        resetForRecovery()
    }

    override fun onCleared() {
        disposeEphemeral()
        super.onCleared()
    }
}

@Composable
internal fun AloeilApp(
    repository: ReadingRepository,
    resetUnreadableStore: (suspend () -> Unit)? = null,
    captureState: CaptureUiState? = null,
) {
    val uiScope = rememberCoroutineScope()
    val state = captureState ?: remember { CaptureUiState() }
    DisposableEffect(state, captureState) {
        onDispose { if (captureState == null) state.disposeEphemeral() }
    }
    var step by state.stepState
    var deleteReturnStep by state.deleteReturnStepState
    var archiveReturnPending by rememberSaveable { mutableStateOf(false) }
    var csvReturnPending by rememberSaveable { mutableStateOf(false) }
    var sittingId by state.sittingIdState
    var readingId by state.readingIdState
    var eye by state.eyeState
    var value by state.valueState
    var rangeState by state.rangeStateState
    var note by state.noteState
    var noteRejected by state.noteRejectedState
    var saved by state.savedState
    var selectedSitting by state.selectedSittingState
    var fromHistory by state.fromHistoryState
    var historyReturnToFinished by state.historyReturnToFinishedState
    var csvReturnStep by rememberSaveable { mutableStateOf(Step.START) }
    var captureSittingId by state.captureSittingIdState
    var hasOpenSitting by state.hasOpenSittingState
    var busy by state.busyState
    var message by state.messageState
    var valueError by state.valueErrorState
    var startupAttempt by state.startupAttemptState

    val editingDraft = step in setOf(
        Step.EYE, Step.VALUE, Step.NOTE, Step.REVIEW,
        Step.CORRECT_CHOICE, Step.CORRECT_EYE, Step.CORRECT_VALUE, Step.CORRECT_NOTE,
        Step.CORRECT_REVIEW_EYE, Step.CORRECT_REVIEW_VALUE, Step.CORRECT_REVIEW_NOTE,
    )
    BlockSystemBackWhenUnsafe(busy || editingDraft)

    LaunchedEffect(step) {
        if (step == Step.ARCHIVE) archiveReturnPending = true
        else if (step != Step.LOADING) archiveReturnPending = false
        if (step == Step.CSV_EXPORT) csvReturnPending = true
        else if (step != Step.LOADING) csvReturnPending = false
    }

    LaunchedEffect(startupAttempt) {
        if (state.initialized) return@LaunchedEffect
        try {
            val discardedDraft = withContext(Dispatchers.IO) { repository.verifyReadable() }
            val recovered = withContext(Dispatchers.IO) { repository.recoverDraft() }
            if (recovered != null) {
                val (draft, committed) = recovered
                sittingId = draft.sittingId
                readingId = draft.readingId
                eye = draft.eye
                value = draft.input
                // In a note step the existing rejection flag belongs to the note editor.
                noteRejected = draft.inputRejected &&
                    (draft.step == Step.NOTE.name || draft.step == Step.CORRECT_NOTE.name)
                valueError = if (draft.inputRejected && !noteRejected) R.string.error_length else null
                rangeState = draft.rangeState
                note = draft.note
                fromHistory = draft.fromHistory
                val open = withContext(Dispatchers.IO) { repository.openSitting() }
                hasOpenSitting = open != null
                if (fromHistory) {
                    captureSittingId = open?.id.orEmpty()
                    selectedSitting = withContext(Dispatchers.IO) {
                        repository.allSittings().firstOrNull { it.id == draft.sittingId }
                    }
                }
                saved = committed
                step = runCatching { Step.valueOf(restoredDraftStep(draft, committed)) }
                    .getOrDefault(Step.EYE)
            } else {
                val open = withContext(Dispatchers.IO) { repository.openSitting() }
                if (open != null) {
                    sittingId = open.id
                    hasOpenSitting = true
                }
                if (discardedDraft) message = R.string.recovery_draft_discarded
                step = when {
                    csvReturnPending -> Step.CSV_EXPORT
                    archiveReturnPending -> Step.ARCHIVE
                    else -> Step.START
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: UnreadableLocalStoreException) {
            message = null
            step = Step.RECOVERY
        } catch (_: Exception) {
            message = null
            step = Step.STARTUP_RETRY
            return@LaunchedEffect
        }
        state.initialized = true
    }

    // Capture all fields in the same composition snapshot, before IO can suspend or be canceled.
    val draftCheckpoint = if (!busy && sittingId.isNotEmpty() && readingId.isNotEmpty() && editingDraft) {
        DraftCheckpoint(
            sittingId, readingId, step.name, eye, value,
            when (step) {
                Step.VALUE, Step.CORRECT_VALUE -> "reading"
                Step.NOTE, Step.CORRECT_NOTE -> "note"
                Step.EYE, Step.CORRECT_EYE -> "eye"
                else -> "heading"
            },
            baseRevision = if (step.name.startsWith("CORRECT_")) saved?.revision else null,
            rangeState = rangeState,
            note = note,
            fromHistory = fromHistory,
            inputRejected = if (step == Step.NOTE || step == Step.CORRECT_NOTE) {
                noteRejected
            } else valueError == R.string.error_length,
        )
    } else null
    LaunchedEffect(draftCheckpoint) {
        if (draftCheckpoint != null) {
            try {
                withContext(Dispatchers.IO) { repository.saveDraft(draftCheckpoint) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = R.string.error_storage
            }
        }
    }

    fun beginSitting() {
        busy = true
        message = null
        state.launchMutation {
            try {
                if (!hasOpenSitting) {
                    sittingId = withContext(Dispatchers.IO) { repository.startSitting() }
                    hasOpenSitting = true
                }
                readingId = newReadingId()
                eye = null
                value = ""
                valueError = null
                rangeState = null
                note = ""
                noteRejected = false
                saved = null
                step = Step.EYE
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = R.string.error_storage
            } finally {
                busy = false
            }
        }
    }

    fun validateValue(): Boolean {
        if (valueError == R.string.error_length) return false
        valueError = when (val result = ReadingValue.parse(value)) {
            is ReadingValueResult.Valid -> null
            is ReadingValueResult.Invalid -> when (result.reason) {
                Reason.EMPTY -> R.string.error_empty
                Reason.NUMBER -> R.string.error_number
                Reason.DECIMAL -> R.string.error_decimal
                Reason.LENGTH -> R.string.error_length
            }
        }
        return valueError == null
    }

    fun saveReading() {
        val selected = eye ?: return
        busy = true
        message = null
        state.launchMutation {
            val committed = try {
                withContext(Dispatchers.IO) {
                    if (rangeState == null) {
                        repository.record(readingId, sittingId, selected, value, note)
                    } else {
                        repository.recordRange(readingId, sittingId, selected, rangeState!!, note)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (committed == null) {
                message = R.string.error_save
                step = Step.REVIEW
            } else {
                saved = committed
                step = Step.SAVED
                captureMutationResult { withContext(Dispatchers.IO) { repository.clearDraft() } }
            }
            busy = false
        }
    }

    fun chooseCorrection(nextStep: Step) {
        val current = saved ?: return
        // Starting a different correction discards edits abandoned with Back.
        eye = current.eye
        value = current.value
        rangeState = current.rangeState
        note = current.note.orEmpty()
        noteRejected = false
        valueError = null
        step = nextStep
    }

    fun saveCorrection() {
        val current = saved ?: return
        val selected = eye ?: return
        busy = true
        message = null
        state.launchMutation {
            val corrected = try {
                withContext(Dispatchers.IO) {
                    val operationId = current.id + ":correct:" + (current.revision + 1)
                    when (step) {
                        Step.CORRECT_REVIEW_EYE ->
                            repository.correctEye(operationId, current.id, current.revision, selected)
                        Step.CORRECT_REVIEW_NOTE ->
                            repository.correctNote(operationId, current.id, current.revision, note)
                        Step.CORRECT_REVIEW_VALUE ->
                            if (rangeState == null) {
                                repository.correct(operationId, current.id, current.revision, current.eye, value)
                            } else {
                                repository.correctRange(operationId, current.id, current.revision, rangeState!!)
                            }
                        else -> null
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (corrected == null) {
                message = R.string.error_correction_save
            } else {
                saved = corrected
                step = Step.CORRECT_SAVED
                captureMutationResult { withContext(Dispatchers.IO) { repository.clearDraft() } }
            }
            busy = false
        }
    }

    fun undoCorrection() {
        val current = saved ?: return
        busy = true
        message = null
        state.launchMutation {
            val result = captureMutationResult {
                withContext(Dispatchers.IO) {
                    repository.undoCorrection(
                        current.id + ":undo:" + (current.revision + 1),
                        current.id, current.revision,
                    )
                }
            }
            val undone = result.getOrNull()
            when {
                result.isFailure -> message = R.string.error_storage
                undone == null -> message = R.string.nothing_to_undo
                else -> {
                    saved = undone
                    step = Step.UNDO_DONE
                }
            }
            busy = false
        }
    }

    fun abandonCorrection() {
        val current = saved ?: return
        busy = true
        message = null
        state.launchMutation {
            val recorded = captureMutationResult {
                withContext(Dispatchers.IO) {
                    repository.saveDraft(
                        DraftCheckpoint(
                            sittingId, current.id, Step.SAVED.name,
                            current.eye, current.value, "heading",
                            rangeState = current.rangeState, note = current.note.orEmpty(),
                            fromHistory = fromHistory,
                        ),
                    )
                }
            }.isSuccess
            if (recorded) {
                eye = current.eye
                value = current.value
                rangeState = current.rangeState
                note = current.note.orEmpty()
                noteRejected = false
                step = Step.SAVED
            } else {
                message = R.string.error_storage
            }
            busy = false
        }
    }

    fun confirmDeletion() {
        deleteReturnStep = step
        step = Step.DELETE_CONFIRM
    }

    fun deleteReading() {
        val current = saved ?: return
        busy = true
        message = null
        state.launchMutation {
            val deleted = captureMutationResult {
                withContext(Dispatchers.IO) {
                    repository.deleteReading(current.id, current.revision)
                }
            }.getOrDefault(false)
            if (deleted) {
                captureMutationResult { withContext(Dispatchers.IO) { repository.clearDraft() } }
                saved = null
                readingId = ""
                eye = null
                value = ""
                rangeState = null
                note = ""
                noteRejected = false
                step = Step.DELETED
            } else {
                message = R.string.error_delete
            }
            busy = false
        }
    }

    fun enterCsv() {
        csvReturnStep = step
        step = Step.CSV_EXPORT
    }

    fun enterHistory() {
        // Only Start and Finished currently expose History. Keep the return target safe
        // even if another screen gains a History entry point later.
        historyReturnToFinished = step == Step.FINISHED
        captureSittingId = sittingId
        step = Step.HISTORY
    }

    fun returnToHistory() {
        busy = true
        state.launchMutation {
            val cleared = captureMutationResult {
                withContext(Dispatchers.IO) { repository.clearDraft() }
            }.isSuccess
            if (cleared) {
                sittingId = captureSittingId
                saved = null
                selectedSitting = null
                fromHistory = false
                step = Step.HISTORY
                message = null
            } else {
                message = R.string.error_storage
            }
            busy = false
        }
    }

    fun finishSitting() {
        busy = true
        message = null
        state.launchMutation {
            val finished = captureMutationResult {
                withContext(Dispatchers.IO) { repository.finishSitting(sittingId) }
            }.getOrDefault(false)
            if (finished) {
                captureMutationResult { withContext(Dispatchers.IO) { repository.clearDraft() } }
                hasOpenSitting = false
                step = Step.FINISHED
            } else {
                message = R.string.error_storage
            }
            busy = false
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (step) {
                    Step.LOADING -> Heading(R.string.loading)
                    Step.STARTUP_RETRY -> {
                        Heading(R.string.startup_retry_title)
                        Text(stringResource(R.string.startup_retry_body),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                        Action(R.string.startup_retry, busy) {
                            step = Step.LOADING
                            startupAttempt += 1
                        }
                    }
                    Step.RECOVERY -> {
                        Heading(R.string.recovery_unreadable_title)
                        Text(stringResource(R.string.recovery_unreadable_body))
                        Text(stringResource(R.string.recovery_keep_backup))
                        Action(R.string.recovery_prepare_reset, busy || resetUnreadableStore == null) {
                            step = Step.RECOVERY_CONFIRM
                        }
                    }
                    Step.RECOVERY_CONFIRM -> {
                        Heading(R.string.recovery_confirm_title)
                        Text(stringResource(R.string.recovery_confirm_body))
                        Action(R.string.recovery_confirm_reset, busy || resetUnreadableStore == null) {
                            busy = true
                            uiScope.launch {
                                try {
                                    resetUnreadableStore?.invoke()
                                        ?: error("Recovery reset is unavailable")
                                } catch (failure: RecoveryResetFailure) {
                                    message = if (failure.databaseDeleted) {
                                        R.string.recovery_key_cleanup_error
                                    } else {
                                        R.string.recovery_reset_error
                                    }
                                    step = Step.RECOVERY
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    message = R.string.recovery_reset_error
                                    step = Step.RECOVERY
                                } finally {
                                    busy = false
                                }
                            }
                        }
                        Secondary(R.string.back, busy) { step = Step.RECOVERY }
                    }
                    Step.START -> {
                        Heading(if (hasOpenSitting) R.string.interrupted_title else R.string.start_sitting)
                        if (hasOpenSitting) Text(stringResource(R.string.interrupted_body))
                        Action(if (hasOpenSitting) R.string.resume_sitting else R.string.start_sitting, busy) {
                            beginSitting()
                        }
                        Secondary(R.string.archive_title, busy) { step = Step.ARCHIVE }
                        Secondary(R.string.history_title, busy) { enterHistory() }
                        Secondary(R.string.csv_title, busy) { enterCsv() }
                    }
                    Step.EYE, Step.CORRECT_EYE -> {
                        Heading(if (step == Step.EYE) R.string.choose_eye else R.string.correct_eye)
                        EyeOptions(eye) { eye = it }
                        Action(R.string.continue_action, busy || eye == null) {
                            step = if (step == Step.EYE) Step.VALUE else Step.CORRECT_REVIEW_EYE
                        }
                        Secondary(R.string.back, busy) {
                            if (step == Step.CORRECT_EYE) {
                                step = Step.CORRECT_CHOICE
                            } else {
                                busy = true
                                state.launchMutation {
                                    val cleared = captureMutationResult {
                                        withContext(Dispatchers.IO) { repository.clearDraft() }
                                    }.isSuccess
                                    if (cleared) {
                                        readingId = ""
                                        eye = null
                                        value = ""
                                        rangeState = null
                                        note = ""
                                        noteRejected = false
                                        step = Step.START
                                    } else {
                                        message = R.string.error_storage
                                    }
                                    busy = false
                                }
                            }
                        }
                    }
                    Step.VALUE, Step.CORRECT_VALUE -> {
                        Heading(if (step == Step.VALUE) R.string.enter_reading else R.string.correct_value)
                        ValueField(value, valueError, {
                            // Repeated text callbacks are not a correction of a rejected edit.
                            // Read the current state here, including edits before recomposition.
                            if (it != value) {
                                value = it
                                rangeState = null
                                valueError = null
                            }
                        }, onTooLong = { valueError = R.string.error_length })
                        Action(R.string.continue_action, busy || valueError == R.string.error_length) {
                            if (validateValue()) {
                                rangeState = null
                                step = if (step == Step.VALUE) Step.NOTE else Step.CORRECT_REVIEW_VALUE
                            }
                        }
                        Text(stringResource(R.string.range_state_explain))
                        Secondary(R.string.below_range, busy) {
                            value = ""
                            rangeState = RangeState.BELOW_RANGE
                            valueError = null
                            step = if (step == Step.VALUE) Step.NOTE else Step.CORRECT_REVIEW_VALUE
                        }
                        Secondary(R.string.above_range, busy) {
                            value = ""
                            rangeState = RangeState.ABOVE_RANGE
                            valueError = null
                            step = if (step == Step.VALUE) Step.NOTE else Step.CORRECT_REVIEW_VALUE
                        }
                        Secondary(R.string.back, busy) {
                            step = if (step == Step.VALUE) Step.EYE else Step.CORRECT_CHOICE
                        }
                    }
                    Step.NOTE, Step.CORRECT_NOTE -> {
                        val correcting = step == Step.CORRECT_NOTE
                        Heading(if (correcting) R.string.correct_note else R.string.add_note)
                        NoteField(note, noteRejected) { proposed ->
                            if (proposed.length > 1000) {
                                noteRejected = true
                            } else if (proposed != note) {
                                note = proposed
                                noteRejected = false
                            }
                        }
                        if (noteRejected) {
                            Secondary(R.string.keep_note, busy) { noteRejected = false }
                        }
                        Action(R.string.continue_action, busy || noteRejected) {
                            if (!busy && !noteRejected) {
                                step = if (correcting) Step.CORRECT_REVIEW_NOTE else Step.REVIEW
                            }
                        }
                        Secondary(R.string.back, busy) {
                            step = if (correcting) Step.CORRECT_CHOICE else Step.VALUE
                        }
                    }
                    Step.REVIEW -> {
                        Heading(R.string.review_before_save)
                        Text(stringResource(R.string.not_saved))
                        Text(stringResource(R.string.eye_summary, eyeLabel(eye)))
                        Text(stringResource(R.string.reading_summary, readingLabel(value, rangeState)))
                        if (note.isNotEmpty()) Text(stringResource(R.string.note_summary, note))
                        Action(if (busy) R.string.saving else R.string.save_reading, busy) { saveReading() }
                        Secondary(R.string.back, busy) { step = Step.NOTE }
                    }
                    Step.SAVED -> {
                        Heading(R.string.saved_on_phone)
                        BackupStatus(saved)
                        if (fromHistory) {
                            Action(R.string.history_back, busy) { returnToHistory() }
                        } else {
                            Action(R.string.add_another, busy) {
                                readingId = newReadingId()
                                eye = null
                                value = ""
                                rangeState = null
                                note = ""
                                noteRejected = false
                                valueError = null
                                saved = null
                                message = null
                                step = Step.EYE
                            }
                        }
                        Secondary(R.string.correct_reading, busy) {
                            val current = saved ?: return@Secondary
                            readingId = current.id
                            eye = current.eye
                            value = current.value
                            rangeState = current.rangeState
                            note = current.note.orEmpty()
                            noteRejected = false
                            step = Step.CORRECT_CHOICE
                        }
                        if (!fromHistory) {
                            Secondary(R.string.finish_sitting, busy) { step = Step.FINISH }
                        }
                        Secondary(R.string.delete_reading, busy) { confirmDeletion() }
                    }
                    Step.CORRECT_CHOICE -> {
                        Heading(R.string.choose_correction)
                        Action(R.string.correct_eye, busy) { chooseCorrection(Step.CORRECT_EYE) }
                        Secondary(R.string.correct_value, busy) { chooseCorrection(Step.CORRECT_VALUE) }
                        Secondary(R.string.correct_note, busy) { chooseCorrection(Step.CORRECT_NOTE) }
                        Secondary(R.string.back, busy) { if (!busy) abandonCorrection() }
                    }
                    Step.CORRECT_REVIEW_EYE, Step.CORRECT_REVIEW_VALUE, Step.CORRECT_REVIEW_NOTE -> {
                        Heading(R.string.review_correction)
                        val current = saved
                        if (step == Step.CORRECT_REVIEW_EYE) {
                            Text(stringResource(R.string.previous_eye, eyeLabel(current?.eye)))
                            Text(stringResource(R.string.corrected_eye, eyeLabel(eye)))
                        } else if (step == Step.CORRECT_REVIEW_NOTE) {
                            Text(stringResource(R.string.previous_note, current?.note.orEmpty()))
                            Text(stringResource(R.string.corrected_note, note))
                        } else {
                            Text(stringResource(
                                R.string.previous_reading,
                                readingLabel(current?.value.orEmpty(), current?.rangeState),
                            ))
                            Text(stringResource(R.string.corrected_reading, readingLabel(value, rangeState)))
                        }
                        Action(if (busy) R.string.correction_saving else R.string.save_correction, busy) {
                            saveCorrection()
                        }
                        Secondary(R.string.back, busy) {
                            step = when (step) {
                                Step.CORRECT_REVIEW_EYE -> Step.CORRECT_EYE
                                Step.CORRECT_REVIEW_NOTE -> Step.CORRECT_NOTE
                                else -> Step.CORRECT_VALUE
                            }
                        }
                    }
                    Step.CORRECT_SAVED -> {
                        Heading(R.string.correction_saved)
                        BackupStatus(saved)
                        if (fromHistory) {
                            Action(R.string.history_back, busy) { returnToHistory() }
                        } else {
                            Action(R.string.add_another, busy) {
                                readingId = newReadingId()
                                eye = null
                                value = ""
                                rangeState = null
                                note = ""
                                noteRejected = false
                                valueError = null
                                saved = null
                                message = null
                                step = Step.EYE
                            }
                        }
                        Secondary(R.string.undo_correction, busy) { undoCorrection() }
                        if (!fromHistory) {
                            Secondary(R.string.finish_sitting, busy) { step = Step.FINISH }
                        }
                        Secondary(R.string.delete_reading, busy) { confirmDeletion() }
                    }
                    Step.UNDO_DONE -> {
                        Heading(R.string.undo_done)
                        BackupStatus(saved)
                        if (fromHistory) {
                            Action(R.string.history_back, busy) { returnToHistory() }
                        } else {
                            Action(R.string.add_another, busy) {
                                readingId = newReadingId()
                                eye = null
                                value = ""
                                rangeState = null
                                note = ""
                                noteRejected = false
                                valueError = null
                                saved = null
                                message = null
                                step = Step.EYE
                            }
                        }
                        if (!fromHistory) {
                            Secondary(R.string.finish_sitting, busy) { step = Step.FINISH }
                        }
                        Secondary(R.string.delete_reading, busy) { confirmDeletion() }
                    }
                    Step.FINISH -> {
                        Heading(R.string.finish_title)
                        Text(stringResource(R.string.finish_body))
                        Action(R.string.finish, busy) { finishSitting() }
                        Secondary(R.string.keep_recording, busy) {
                            if (saved != null) step = Step.SAVED else beginSitting()
                        }
                    }
                    Step.FINISHED -> {
                        Heading(R.string.sitting_finished)
                        Action(R.string.start_sitting, busy) { beginSitting() }
                        Secondary(R.string.archive_title, busy) { step = Step.ARCHIVE }
                        Secondary(R.string.history_title, busy) { enterHistory() }
                        Secondary(R.string.csv_title, busy) { enterCsv() }
                    }
                    Step.DELETE_CONFIRM -> {
                        Heading(R.string.delete_confirm_title)
                        Text(stringResource(R.string.eye_summary, eyeLabel(saved?.eye)))
                        Text(stringResource(
                            R.string.reading_summary,
                            readingLabel(saved?.value.orEmpty(), saved?.rangeState),
                        ))
                        Text(stringResource(R.string.delete_confirm_body))
                        Action(R.string.confirm_delete, busy) { deleteReading() }
                        Secondary(R.string.keep_reading, busy) {
                            step = deleteReturnStep
                        }
                    }
                    Step.DELETED -> {
                        Heading(R.string.deleted_on_phone)
                        Text(stringResource(R.string.deleted_backup_warning))
                        if (fromHistory) {
                            Action(R.string.history_back, busy) { returnToHistory() }
                        } else {
                            Action(R.string.add_another, busy) { beginSitting() }
                            Secondary(R.string.finish_sitting, busy) { step = Step.FINISH }
                        }
                    }
                    Step.HISTORY -> HistoryScreen(
                        repository = repository,
                        onSelect = { reading, sitting ->
                            fromHistory = true
                            saved = reading
                            selectedSitting = sitting
                            sittingId = reading.sittingId
                            readingId = reading.id
                            eye = reading.eye
                            value = reading.value
                            rangeState = reading.rangeState
                            note = reading.note.orEmpty()
                            noteRejected = false
                            step = Step.HISTORY_READING
                        },
                        onBack = { step = if (historyReturnToFinished) Step.FINISHED else Step.START },
                    )
                    Step.HISTORY_READING -> {
                        val current = saved
                        if (current != null) {
                            HistoryReadingDetail(
                                reading = current,
                                sitting = selectedSitting,
                                busy = busy,
                                onCorrect = { step = Step.CORRECT_CHOICE },
                                onUndo = { undoCorrection() },
                                onDelete = { confirmDeletion() },
                                onBack = { returnToHistory() },
                            )
                        }
                    }
                    Step.CSV_EXPORT -> CsvExportScreen(repository) { step = csvReturnStep }
                    Step.ARCHIVE -> ArchiveTransferScreen(repository) {
                        busy = true
                        step = Step.LOADING
                        state.launchMutation {
                            try {
                                val open = withContext(Dispatchers.IO) {
                                    repository.openSitting()
                                }
                                sittingId = open?.id.orEmpty()
                                hasOpenSitting = open != null
                                step = Step.START
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                message = R.string.error_storage
                                step = Step.ARCHIVE
                            } finally {
                                busy = false
                            }
                        }
                    }
                }
                message?.let {
                    Text(
                        stringResource(it),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun Heading(id: Int) {
    Text(
        stringResource(id),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineMedium,
    )
}

@Composable
private fun Action(id: Int, disabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = !disabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(stringResource(id)) }
}

@Composable
internal fun Secondary(id: Int, busy: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(stringResource(id)) }
}

@Composable
private fun EyeOptions(selected: Eye?, onSelect: (Eye) -> Unit) {
    Column(modifier = Modifier.selectableGroup()) {
        for (choice in listOf(Eye.LEFT, Eye.RIGHT)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(
                        selected = selected == choice,
                        role = Role.RadioButton,
                        onClick = { onSelect(choice) },
                    ),
            ) {
                RadioButton(selected = selected == choice, onClick = null)
                Text(stringResource(if (choice == Eye.LEFT) R.string.left_eye else R.string.right_eye))
            }
        }
    }
}

@Composable
private fun ValueField(
    value: String,
    error: Int?,
    onChange: (String) -> Unit,
    onTooLong: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { proposed ->
            if (proposed.length <= ReadingValue.MAX_LENGTH) onChange(proposed) else onTooLong()
        },
        label = { Text(stringResource(R.string.reading_label)) },
        supportingText = { Text(stringResource(error ?: R.string.reading_hint)) },
        isError = error != null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().moveFocusOnTab(),
    )
}

@Composable
internal fun eyeLabel(eye: Eye?): String = when (eye) {
    Eye.LEFT -> stringResource(R.string.left_eye)
    Eye.RIGHT -> stringResource(R.string.right_eye)
    null -> ""
}

@Composable
private fun NoteField(note: String, rejected: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = note,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.note_label)) },
        isError = rejected,
        supportingText = {
            if (rejected) {
                Text(stringResource(R.string.error_note_length),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            } else {
                Text(stringResource(R.string.note_hint))
            }
        },
        minLines = 2,
        modifier = Modifier.fillMaxWidth().moveFocusOnTab(),
    )
}

@Composable
internal fun readingLabel(value: String, rangeState: RangeState?): String = when (rangeState) {
    RangeState.BELOW_RANGE -> stringResource(R.string.below_range)
    RangeState.ABOVE_RANGE -> stringResource(R.string.above_range)
    null -> stringResource(R.string.numeric_reading, value)
}

@Composable
private fun BackupStatus(reading: Reading?) {
    val id = if (reading?.backupState == BackupState.CONFIRMED) {
        R.string.backup_confirmed
    } else {
        R.string.backup_pending
    }
    Text(stringResource(id), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}
