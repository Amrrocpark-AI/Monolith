package com.monolith

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * CI-only data probe. Invoked explicitly by android-validation.sh against
 * the previous release, the candidate release, and the rollback APK.
 *
 * No app UI, production API, or production database is modified.
 */
@RunWith(AndroidJUnit4::class)
class UpgradeDataProbeTest {

    @Test
    fun seedOrVerifyUpgradeData() {
        val mode = InstrumentationRegistry.getArguments()
            .getString("monolith.upgrade.mode")
        assumeNotNull("This probe is invoked only by the upgrade harness", mode)

        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val markerDirectory = File(target.filesDir, "ci-upgrade-probe")
        val markerFile = File(markerDirectory, "marker.txt")
        val preferenceKey = "preservation_marker"
        val markerValue = "MONOLITH_UPGRADE_DATA_PRESERVED_V1"
        val databaseName = "monolith_ci_upgrade_probe.db"

        when (mode) {
            "seed" -> {
                assertTrue("Could not create app-private marker directory", markerDirectory.mkdirs() || markerDirectory.isDirectory)
                markerFile.writeText(markerValue, Charsets.UTF_8)

                val preferences = target.getSharedPreferences(
                    "monolith_ci_upgrade_probe",
                    Context.MODE_PRIVATE
                )
                assertTrue(
                    "Could not persist SharedPreferences marker",
                    preferences.edit().putString(preferenceKey, markerValue).commit()
                )

                val database = target.openOrCreateDatabase(
                    databaseName,
                    Context.MODE_PRIVATE,
                    null
                )
                try {
                    database.execSQL(
                        "CREATE TABLE IF NOT EXISTS upgrade_probe (id INTEGER PRIMARY KEY, marker TEXT NOT NULL)"
                    )
                    database.execSQL("DELETE FROM upgrade_probe")
                    database.execSQL(
                        "INSERT INTO upgrade_probe (id, marker) VALUES (1, ?)",
                        arrayOf(markerValue)
                    )
                } finally {
                    database.close()
                }
            }

            "verify" -> {
                assertTrue("App-private file marker was lost", markerFile.isFile)
                assertEquals(markerValue, markerFile.readText(Charsets.UTF_8))

                val preferences = target.getSharedPreferences(
                    "monolith_ci_upgrade_probe",
                    Context.MODE_PRIVATE
                )
                assertEquals(markerValue, preferences.getString(preferenceKey, null))

                val database = target.openOrCreateDatabase(
                    databaseName,
                    Context.MODE_PRIVATE,
                    null
                )
                try {
                    val restored = database.rawQuery(
                        "SELECT marker FROM upgrade_probe WHERE id = 1",
                        null
                    ).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                    assertEquals(markerValue, restored)
                } finally {
                    database.close()
                }
            }

            else -> throw IllegalArgumentException("Unknown upgrade probe mode: $mode")
        }
    }
}
