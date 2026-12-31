package heizige.kk.khatkit.app.core.data.sync.s3

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class S3ConfigTest {
    @Test
    fun oldConfigRetainsDefaultAndRootIsExplicit() {
        val config = Json.decodeFromString<S3Config>("{}")
        assertEquals("rikkahub_backups/", config.backupPrefix())
        assertTrue(config.matchesBackup("rikkahub_backups/backup_1.zip"))
        assertTrue(config.copy(path = " / ").matchesBackup("backup_1.zip"))
    }

    @Test
    fun onlyCurrentDirectoryIsEligible() {
        val config = S3Config(path = " /devices/a// ")
        assertEquals("devices/a/", config.backupPrefix())
        assertTrue(config.matchesBackup("devices/a/backup_1.zip"))
        assertFalse(config.matchesBackup("devices/ab/backup_1.zip"))
        assertFalse(config.matchesBackup("devices/a/backup_old/backup_1.zip"))
        assertFalse(config.matchesBackup("devices/a/backup_1.zip.tmp"))
    }
}
