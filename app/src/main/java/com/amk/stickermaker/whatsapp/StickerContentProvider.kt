package com.amk.stickermaker.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.amk.stickermaker.data.StickerRepository
import java.io.File
import java.io.FileNotFoundException

class StickerContentProvider : ContentProvider() {

    companion object {
        private const val TAG = "StickerProvider"
        const val AUTHORITY = "com.amk.stickermaker.stickercontentprovider"

        const val METADATA = "metadata"
        private const val METADATA_CODE = 1
        private const val METADATA_COMMITTED = "metadata_committed"
        private const val METADATA_COMMITTED_CODE = 2
        private const val METADATA_BY_ID_CODE = 3

        const val STICKERS = "stickers"
        private const val STICKERS_CODE = 4

        const val STICKERS_ASSET = "stickers_asset"
        private const val STICKERS_ASSET_CODE = 5
        private const val STICKER_PACK_TRAY_ICON_CODE = 6

        // Exact column names from WhatsApp official spec (Do not modify)
        const val STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier"
        const val STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name"
        const val STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher"
        const val STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon"
        const val ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link"
        const val IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_download_link"
        const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        const val LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        const val IMAGE_DATA_VERSION = "image_data_version"
        const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        const val STICKER_FILE_NAME_IN_QUERY = "sticker_file_name"
        const val STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji"

        private val MATCHER = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, METADATA, METADATA_CODE)
            addURI(AUTHORITY, "$METADATA/*", METADATA_BY_ID_CODE)
            addURI(AUTHORITY, METADATA_COMMITTED, METADATA_COMMITTED_CODE)
            addURI(AUTHORITY, "$METADATA_COMMITTED/*", METADATA_COMMITTED_CODE)
            addURI(AUTHORITY, "$STICKERS/*", STICKERS_CODE)
            addURI(AUTHORITY, "$STICKERS_ASSET/*/*", STICKERS_ASSET_CODE)
            addURI(AUTHORITY, "$STICKERS_ASSET/*", STICKER_PACK_TRAY_ICON_CODE)
        }
    }

    private lateinit var repository: StickerRepository

    override fun onCreate(): Boolean {
        context?.let {
            repository = StickerRepository(it)
        }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val code = MATCHER.match(uri)
        Log.d(TAG, "query: $uri -> matched code $code")
        val cursor: Cursor? = when (code) {
            METADATA_CODE, METADATA_COMMITTED_CODE -> getPackMetadataCursor(null)
            METADATA_BY_ID_CODE -> {
                val packId = uri.lastPathSegment
                getPackMetadataCursor(packId)
            }
            STICKERS_CODE -> {
                val packId = uri.lastPathSegment ?: ""
                getStickersCursor(packId)
            }
            else -> {
                val segments = uri.pathSegments
                if (segments.isNotEmpty() && segments[0] == METADATA) {
                    val packId = if (segments.size > 1) segments[1] else null
                    getPackMetadataCursor(packId)
                } else if (segments.isNotEmpty() && segments[0] == STICKERS) {
                    val packId = if (segments.size > 1) segments[1] else ""
                    getStickersCursor(packId)
                } else {
                    null
                }
            }
        }
        cursor?.setNotificationUri(context?.contentResolver, uri)
        return cursor
    }

    private fun getPackMetadataCursor(packIdentifier: String?): Cursor {
        val columns = arrayOf(
            STICKER_PACK_IDENTIFIER_IN_QUERY,
            STICKER_PACK_NAME_IN_QUERY,
            STICKER_PACK_PUBLISHER_IN_QUERY,
            STICKER_PACK_ICON_IN_QUERY,
            ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
            IOS_APP_DOWNLOAD_LINK_IN_QUERY,
            PUBLISHER_EMAIL,
            PUBLISHER_WEBSITE,
            PRIVACY_POLICY_WEBSITE,
            LICENSE_AGREEMENT_WEBSITE,
            IMAGE_DATA_VERSION,
            AVOID_CACHE,
            ANIMATED_STICKER_PACK
        )
        val cursor = MatrixCursor(columns)
        val allPacks = repository.loadPacks()
        val packs = if (!packIdentifier.isNullOrBlank()) {
            allPacks.filter {
                it.identifier == packIdentifier ||
                it.identifier.replace("-", "_") == packIdentifier.replace("-", "_")
            }
        } else {
            allPacks
        }

        for (pack in packs) {
            repository.ensureTrayIcon(pack)
            val cleanId = pack.identifier.replace("-", "_")
            cursor.addRow(
                arrayOf<Any?>(
                    cleanId,
                    pack.name,
                    pack.publisher,
                    pack.trayImageFile.ifBlank { "tray_icon.png" },
                    "", // android_play_store_link
                    "", // ios_app_download_link
                    pack.publisherEmail,
                    pack.publisherWebsite,
                    pack.privacyPolicyWebsite,
                    pack.licenseAgreementWebsite,
                    "1", // image_data_version
                    0,   // avoid_cache
                    if (pack.animatedStickerPack) 1 else 0
                )
            )
        }
        return cursor
    }

    private fun getStickersCursor(packIdentifier: String): Cursor {
        val columns = arrayOf(
            STICKER_FILE_NAME_IN_QUERY,
            STICKER_FILE_EMOJI_IN_QUERY
        )
        val cursor = MatrixCursor(columns)
        val allPacks = repository.loadPacks()
        val pack = allPacks.find {
            it.identifier == packIdentifier ||
            it.identifier.replace("-", "_") == packIdentifier.replace("-", "_")
        }

        if (pack != null) {
            for (sticker in pack.stickers) {
                val emojis = if (sticker.emojis.isNotEmpty()) sticker.emojis.take(3).joinToString(",") else "😀"
                cursor.addRow(
                    arrayOf<Any?>(
                        sticker.imageFileName,
                        emojis
                    )
                )
            }
        }
        return cursor
    }

    override fun getType(uri: Uri): String? {
        return when (MATCHER.match(uri)) {
            METADATA_CODE, METADATA_COMMITTED_CODE, METADATA_BY_ID_CODE -> "vnd.android.cursor.dir/vnd.$AUTHORITY.$METADATA"
            STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$AUTHORITY.$STICKERS"
            STICKERS_ASSET_CODE -> "image/webp"
            STICKER_PACK_TRAY_ICON_CODE -> "image/png"
            else -> "image/webp"
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        Log.d(TAG, "openAssetFile: $uri")
        val segments = uri.pathSegments
        if (segments.isEmpty()) {
            throw FileNotFoundException("Invalid URI: $uri")
        }

        val fileName = segments.last()
        val allPacks = repository.loadPacks()

        val pack = if (segments.size >= 3) {
            val packId = segments[segments.size - 2]
            allPacks.find { it.identifier == packId || it.identifier.replace("-", "_") == packId }
        } else {
            allPacks.find { it.trayImageFile == fileName || it.stickers.any { s -> s.imageFileName == fileName } } ?: allPacks.firstOrNull()
        }

        if (pack != null) {
            repository.ensureTrayIcon(pack)
        }

        val packDir = if (pack != null) repository.getPackDirectory(pack.identifier) else File(context?.filesDir, "stickers_asset")
        var targetFile = File(packDir, fileName)

        if (!targetFile.exists() || targetFile.length() == 0L) {
            val baseDir = File(context?.filesDir, "stickers_asset")
            val found = baseDir.walkTopDown().firstOrNull { it.name == fileName && it.length() > 0L }
            if (found != null) {
                targetFile = found
            }
        }

        if (targetFile.exists() && targetFile.length() > 0L) {
            val pfd = ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY)
            return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
        }

        throw FileNotFoundException("Sticker asset file not found: $uri -> ${targetFile.absolutePath}")
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
