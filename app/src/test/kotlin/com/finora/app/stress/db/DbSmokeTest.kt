package com.finora.app.stress.db

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class DbSmokeTest {

    @get:org.junit.Rule val watcher = StressLog.watcher()
    @Test
    fun opensDatabase() {
        DbHarness().use { h ->
            h.db.openHelper.writableDatabase.query("select sqlite_version()").use { c ->
                c.moveToFirst(); StressLog.line("[stress-db] sqlite_version=" + c.getString(0))
            }
            assertEquals(0L, h.txDao.getCurrentBalanceBlocking())
        }
    }
}
