package org.aloeil.app

import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.aloeil.app.data.Eye
import org.aloeil.app.data.ReadingDatabase
import org.aloeil.app.data.ReadingRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NoteLengthDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun newNoteRequiresAnAcceptedEditAfterOverlongPaste() = exercise(false)
    @Test fun correctionCanExplicitlyKeepTheRetainedNote() = exercise(true)

    private fun exercise(correction: Boolean) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, ReadingDatabase::class.java).build()
        val repo = ReadingRepository(db.readings(), SyntheticCipher())
        val state = CaptureUiState()
        val input = if (correction) Step.CORRECT_NOTE else Step.NOTE
        try {
            val sitting = "synthetic-note-length-sitting"
            val id = "synthetic-note-length-reading"
            runBlocking {
                repo.startSitting(sitting)
                if (correction) state.savedState.value = repo.record(id, sitting, Eye.LEFT, "12.3")
            }
            state.initialized = true
            state.stepState.value = input
            state.readingIdState.value = id
            state.sittingIdState.value = sitting
            state.eyeState.value = Eye.LEFT
            state.valueState.value = "12.3"
            state.noteState.value = "synthetic draft"
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent { AloeilApp(repo, captureState = state) }
            }
            fun button(id: Int) = compose.onNode(hasText(context.getString(id)) and hasClickAction())
            val next = button(R.string.continue_action)
            val queued = next.performScrollTo().fetchSemanticsNode()
                .config[SemanticsActions.OnClick].action ?: error("Continue unavailable")
            val field = compose.onNode(hasSetTextAction())
            field.performTextReplacement("n".repeat(1001))
            compose.onNode(hasText(context.getString(R.string.error_note_length))).assertExists()
            next.assertIsNotEnabled()
            compose.runOnIdle {
                queued()
                check(state.stepState.value == input)
                check(state.noteState.value == "synthetic draft")
            }
            if (correction) {
                button(R.string.keep_note).performScrollTo().performClick()
            } else {
                field.performTextReplacement("m".repeat(1000))
            }
            next.assertIsEnabled().performScrollTo().performClick()
            compose.runOnIdle {
                check(state.stepState.value == (if (correction) Step.CORRECT_REVIEW_NOTE else Step.REVIEW))
                check(state.noteState.value == (if (correction) "synthetic draft" else "m".repeat(1000)))
            }
        } finally {
            compose.activityRule.scenario.onActivity { it.setContent { Text("Synthetic test complete") } }
            compose.waitForIdle()
            state.disposeEphemeral()
            db.close()
        }
    }
}
