package org.aloeil.app

import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.core.app.ActivityOptionsCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.atomic.AtomicInteger
import org.aloeil.app.data.ArchiveCodec
import org.aloeil.app.data.ReadingDatabase
import org.aloeil.app.data.ReadingRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArchivePassphraseLengthDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun exportRejectsOversizeReplacementUntilCorrected() =
        exercise(R.string.archive_create, R.string.archive_choose_destination)

    @Test
    fun restoreRejectsOversizeReplacementUntilCorrected() =
        exercise(R.string.archive_restore, R.string.archive_choose_file)

    private fun exercise(route: Int, action: Int) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ReadingDatabase::class.java).build()
        val repository = ReadingRepository(database.readings(), SyntheticCipher())
        // Count picker launches without opening or creating a document.
        val launches = AtomicInteger()
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    launches.incrementAndGet()
                }
            }
        }
        try {
            compose.activityRule.scenario.onActivity { activity ->
                activity.setContent {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                        ArchiveTransferScreen(repository) { }
                    }
                }
            }
            fun button(id: Int) = hasText(context.getString(id)) and hasClickAction()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(button(route)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(button(route)).performClick()
            val field = compose.onNode(hasSetTextAction())
            val next = compose.onNode(button(action))
            val warning = compose.onNode(hasText(context.getString(R.string.archive_passphrase_long)))
            field.performTextReplacement("a".repeat(ArchiveCodec.MIN_PASSPHRASE_LENGTH))
            val queuedClick = next.assertIsEnabled().fetchSemanticsNode()
                .config[SemanticsActions.OnClick].action ?: error("Missing archive action")
            val edit = field.fetchSemanticsNode().config[SemanticsActions.SetText].action
                ?: error("Missing passphrase edit action")

            // Both callbacks run before recomposition can disable the action.
            compose.runOnIdle {
                check(edit(AnnotatedString("b".repeat(ArchiveCodec.MAX_PASSPHRASE_LENGTH + 1))))
                queuedClick()
            }
            warning.assertExists()
            next.assertIsNotEnabled()
            check(field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text.isEmpty())
            check(launches.get() == 0)

            field.performTextReplacement("c".repeat(ArchiveCodec.MAX_PASSPHRASE_LENGTH))
            warning.assertDoesNotExist()
            next.assertIsEnabled().performClick()
            compose.waitUntil(timeoutMillis = 30_000) { launches.get() > 0 }
            check(launches.get() == 1)
        } finally {
            compose.activityRule.scenario.onActivity { it.setContent { Text("Synthetic test complete") } }
            compose.waitForIdle()
            database.close()
        }
    }
}
