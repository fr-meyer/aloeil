package org.aloeil.app

import android.app.job.JobScheduler
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.UUID
import org.aloeil.app.data.ArchiveSnapshotRows
import org.aloeil.app.data.ReadingDao
import org.aloeil.app.data.ReadingDatabase
import org.aloeil.app.data.ReadingRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CsvCacheLoadFailureDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun previousShareCanBeClearedAfterReadingLoadFailure() {
        val activity = compose.activity
        val context = object : ContextWrapper(activity) {
            private val folder = File(activity.cacheDir, "synthetic-load-failure-" + UUID.randomUUID())
            override fun getCacheDir() = folder
        }
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val database = Room.inMemoryDatabaseBuilder(activity, ReadingDatabase::class.java).build()
        val dao = object : ReadingDao by database.readings() {
            override suspend fun archiveSnapshot(): ArchiveSnapshotRows = error("Synthetic load failure")
        }
        val repository = ReadingRepository(dao, SyntheticCipher())
        val clear = hasText(context.getString(R.string.csv_clear_cache)) and hasClickAction()
        val failed = hasText(context.getString(R.string.csv_load_error))
        val cleared = hasText(context.getString(R.string.csv_cache_cleared))
        try {
            val file = CsvShareCache.writeShare(context, emptyList(), emptyList())
            val jobId = CsvShareCache.jobId(file)
            check(file.exists() && scheduler.getPendingJob(jobId) != null)
            compose.setContent {
                CompositionLocalProvider(
                    LocalContext provides context,
                    LocalActivityResultRegistryOwner provides activity,
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        CsvExportScreen(repository, onBack = {})
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(failed).fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodes(clear).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(hasText(context.getString(R.string.csv_save))).assertDoesNotExist()
            compose.onNode(hasText(context.getString(R.string.csv_share))).assertDoesNotExist()
            compose.onNode(clear).performScrollTo().performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(cleared).fetchSemanticsNodes().isNotEmpty()
            }
            check(!file.exists() && scheduler.getPendingJob(jobId) == null)
            compose.onNode(clear).assertDoesNotExist()
            compose.onNode(failed).assertExists()
            compose.onNode(hasText(context.getString(R.string.loading))).assertDoesNotExist()
        } finally {
            database.close()
            CsvShareCache.clearAll(context)
            CsvShareCache.directory(context).delete()
            context.cacheDir.delete()
        }
    }
}
