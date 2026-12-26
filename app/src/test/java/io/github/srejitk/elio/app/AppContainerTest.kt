package io.github.srejitk.elio.app

import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import io.github.srejitk.elio.sync.SyncWorker
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ElioApp::class)
class AppContainerTest {
    private val app get() = ApplicationProvider.getApplicationContext<ElioApp>()
    private val legacy get() = File(app.filesDir, "elio.json")

    @Test fun test_container_uses_roomstore() {
        val c = AppContainer.from(app)
        assertNotNull(AppContainer.roomOf(c))
    }

    @Test fun test_import_runs_before_first_read() {
        legacy.writeText("""{"profile":{"age":41,"male":false,"weightKg":62.0,"caffeineHalfLifeH":5.0,"windDownReminder":true,"theme":"DARK"}}""")
        val c = AppContainer.from(app)
        assertEquals(41, c.store.profile()?.age)
        assertFalse(legacy.exists())
        assertTrue(File(app.filesDir, "elio.json.bak").exists())
    }

    @Test fun test_recovery_note_surfaced() {
        legacy.writeText("{ not json")
        val c = AppContainer.from(app)
        assertNotNull(c.store.takeRecoveryNote())
        assertNull(c.store.takeRecoveryNote())
    }

    @Test fun test_worker_scheduled_once() {
        assertNotNull(SyncWorker.syncRunner)
        val infos = WorkManager.getInstance(app).getWorkInfosForUniqueWork(SyncWorker.WORK_NAME).get()
        assertEquals(1, infos.size)
    }
}
