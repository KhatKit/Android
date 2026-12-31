package heizige.kk.khatkit.app.core.data.sync.s3

import kotlinx.serialization.Serializable

@Serializable
data class S3Config(
    val endpoint: String = "",
    val accessKeyId: String = "",
    val secretAccessKey: String = "",
    val bucket: String = "",
    val region: String = "auto",
    val pathStyle: Boolean = true,
    // 备份文件所在的目录（key 前缀），只用于备份；多台设备共用一个 bucket 时各填一个
    val path: String = "rikkahub_backups",
    val items: List<BackupItem> = listOf(
        BackupItem.DATABASE,
        BackupItem.FILES
    ),
) {
    val host: String
        get() = endpoint
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')

    val isHttps: Boolean
        get() = endpoint.startsWith("https://")

    /** 备份文件的 key 前缀，path 为空时放在 bucket 根下。 */
    fun backupPrefix(): String = path.trim().trim('/').let { if (it.isEmpty()) "" else "$it/" }

    fun matchesBackup(key: String): Boolean {
        val name = key.substringAfterLast('/')
        return name.startsWith("backup_") && name.endsWith(".zip") && key == backupPrefix() + name
    }

    fun bucketUrl(): String {
        return if (pathStyle) {
            "${endpoint.trimEnd('/')}/$bucket"
        } else {
            val scheme = if (isHttps) "https://" else "http://"
            "$scheme$bucket.$host"
        }
    }

    @Serializable
    enum class BackupItem {
        DATABASE,
        FILES,
    }
}
