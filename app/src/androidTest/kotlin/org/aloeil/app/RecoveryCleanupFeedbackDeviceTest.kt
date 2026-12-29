package org.aloeil.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.aloeil.app.data.Eye
import org.aloeil.app.data.MissingReadingKeyException
import org.aloeil.app.data.ReadingDatabase
import org.aloeil.app.data.ReadingRepository
import org.aloeil.app.data.UnreadableLocalStoreException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Only the in-memory fixture is cleared. The key cleanup callback always fails. */
@RunWith(AndroidJUnit4::class)
class RecoveryCleanupFeedbackDeviceTest {
    @get:Rule val compose = createComposeRule()

    private val staleReassurances = mapOf(
        Locale.ENGLISH to "Nothing has been deleted",
        Locale.FRENCH to "Rien n’a été supprimé",
        Locale.KOREAN to "아직 삭제된 데이터는 없습니다",
    )

    @Test
    fun recoveryBodyIsNeutralInEverySupportedLanguage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for ((locale, stale) in staleReassurances) {
            val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
            val body = context.createConfigurationContext(config).getString(R.string.recovery_unreadable_body)
            check(!body.contains(stale)) { "Contradictory reset feedback in $locale" }
        }
    }

    @Test
    fun startupReportsDeletionWhenKeyCleanupFails() = exercise(startup = true)

    @Test
    fun appReportsDeletionWhenKeyCleanupFails() = exercise(startup = false)

    private fun exercise(startup: Boolean) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, ReadingDatabase::class.java).build()
        try {
            val original = ReadingRepository(db.readings(), SyntheticCipher())
            runBlocking {
                val sitting = original.startSitting("synthetic-sitting")
                original.record("synthetic-reading", sitting, Eye.LEFT, "12.3")
            }
            val unreadable = ReadingRepository(db.readings(), SyntheticCipher(8))
            val reset: suspend () -> Unit = {
                withContext(Dispatchers.IO) {
                    resetUnreadableLocalStore(
                        deleteDatabase = { db.clearAllTables() },
                        deleteKey = { error("Synthetic key cleanup failure") },
                    )
                }
            }
            compose.setContent {
                if (startup) {
                    AloeilStartup(
                        Result.failure(UnreadableLocalStoreException(MissingReadingKeyException())),
                        resetUnreadableStore = reset,
                    )
                } else {
                    AloeilApp(unreadable, resetUnreadableStore = reset)
                }
            }
            fun tap(id: Int) {
                val action = hasText(context.getString(id)) and hasClickAction()
                compose.waitUntil(timeoutMillis = 10_000) {
                    compose.onAllNodes(action).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNode(action).performScrollTo().performClick()
            }
            tap(R.string.recovery_prepare_reset)
            runBlocking { check(db.readings().allReadings().size == 1) }
            tap(R.string.recovery_confirm_reset)
            val status = hasText(context.getString(R.string.recovery_key_cleanup_error))
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(status).fetchSemanticsNodes().isNotEmpty()
            }
            runBlocking { check(db.readings().allReadings().isEmpty()) }
            compose.onNode(status).assertExists()
            compose.onNode(hasText(context.getString(R.string.recovery_reset_error))).assertDoesNotExist()
            for (stale in staleReassurances.values) {
                compose.onNode(hasText(stale, substring = true)).assertDoesNotExist()
            }
        } finally {
            db.close()
        }
    }
}
