package com.amk.stickermaker.updater

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import com.amk.stickermaker.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelogAr: String = "",
    val changelogEn: String = "",
    val releaseDate: String = "",
    val isForceUpdate: Boolean = false,
    val fileSizeBytes: Long = 0L
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: UpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersionName: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

class AppUpdaterManager(private val context: Context) {

    companion object {
        const val UPDATE_JSON_URL = "https://raw.githubusercontent.com/AMK500/Sticker-Maker/main/update.json"
        const val GITHUB_RELEASES_API = "https://api.github.com/repos/AMK500/Sticker-Maker/releases/latest"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        // Try direct update.json first
        val fromJson = fetchUpdateFromJson()
        if (fromJson != null) {
            return@withContext if (fromJson.versionCode > BuildConfig.VERSION_CODE) {
                UpdateCheckResult.UpdateAvailable(fromJson)
            } else {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        }

        // Fallback to GitHub Releases API
        val fromGithub = fetchUpdateFromGithubReleases()
        if (fromGithub != null) {
            return@withContext if (fromGithub.versionCode > BuildConfig.VERSION_CODE) {
                UpdateCheckResult.UpdateAvailable(fromGithub)
            } else {
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        }

        UpdateCheckResult.Error("تعذر الاتصال بخادم التحديثات، يرجى التحقق من اتصال الإنترنت.")
    }

    private fun fetchUpdateFromJson(): UpdateInfo? {
        return try {
            val url = URL(UPDATE_JSON_URL)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            if (connection.responseCode == 200) {
                val text = connection.inputStream.bufferedReader().use(BufferedReader::readText)
                json.decodeFromString<UpdateInfo>(text)
            } else null
        } catch (e: Exception) {
            null
        }
    }

    private fun fetchUpdateFromGithubReleases(): UpdateInfo? {
        return try {
            val url = URL(GITHUB_RELEASES_API)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "StickerMakerApp")
            }
            if (connection.responseCode == 200) {
                val text = connection.inputStream.bufferedReader().use(BufferedReader::readText)
                val root = json.parseToJsonElement(text).jsonObject
                val tagName = root["tag_name"]?.jsonPrimitive?.content ?: "v1.0.0"
                val body = root["body"]?.jsonPrimitive?.content ?: ""

                // Extract numeric code from tag (e.g. v1.0.2 -> 102 or parse digits)
                val cleanVersion = tagName.removePrefix("v").trim()
                val code = cleanVersion.replace(".", "").toIntOrNull() ?: (BuildConfig.VERSION_CODE + 1)

                var apkDownloadUrl = ""
                val assets = root["assets"]?.toString()
                if (assets != null && assets.contains("browser_download_url")) {
                    val regex = """"browser_download_url":\s*"([^"]+\.apk)"""".toRegex()
                    val match = regex.find(text)
                    if (match != null) {
                        apkDownloadUrl = match.groupValues[1]
                    }
                }

                if (apkDownloadUrl.isNotBlank()) {
                    UpdateInfo(
                        versionCode = code,
                        versionName = cleanVersion,
                        apkUrl = apkDownloadUrl,
                        changelogAr = body.ifBlank { "تحسينات عامة وميزات جديدة لصنع ملصقات واتساب." },
                        changelogEn = body.ifBlank { "General improvements and new sticker features." }
                    )
                } else null
            } else null
        } catch (e: Exception) {
            null
        }
    }

    fun startDownloadAndInstall(info: UpdateInfo) {
        val fileName = "StickerMaker-v${info.versionName}.apk"
        val destinationFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            fileName
        )
        if (destinationFile.exists()) {
            destinationFile.delete()
        }

        val request = DownloadManager.Request(Uri.parse(info.apkUrl)).apply {
            setTitle("تنزيل تحديث صانع الملصقات v${info.versionName}")
            setDescription("جاري تنزيل ملف التحديث...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationUri(Uri.fromFile(destinationFile))
            setMimeType("application/vnd.android.package-archive")
        }

        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = downloadManager.enqueue(request)

        Toast.makeText(context, "بدأ تنزيل التحديث في الخلفية...", Toast.LENGTH_SHORT).show()

        // Listen for download completion
        val onComplete = object : BroadcastReceiver() {
            override fun onReceive(ctxt: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id == downloadId) {
                    try {
                        ctxt.unregisterReceiver(this)
                    } catch (ignored: Exception) {}
                    installApk(destinationFile)
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(
                onComplete,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                Context.RECEIVER_EXPORTED
            )
        } else {
            context.registerReceiver(
                onComplete,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            )
        }
    }

    fun installApk(apkFile: File) {
        if (!apkFile.exists()) {
            Toast.makeText(context, "ملف التحديث غير موجود", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val apkUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }

            context.startActivity(installIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "فشل بدء تثبيت التحديث: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
