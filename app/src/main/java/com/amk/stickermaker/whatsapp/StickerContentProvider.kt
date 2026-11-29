package com.amk.stickermaker.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.amk.stickermaker.data.StickerRepository
import java.io.File
import java.io.FileNotFoundException

class StickerContentProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = "com.amk.stickermaker.stickercontentprovider"
        const val METADATA = "metadata"
        private const val METADATA_CODE = 1
        private const val METADATA_COMMITTED = "metadata_committed"
        private const val METADATA_COMMITTED_CODE = 2
        private const val METADATA_BY_ID_CODE = 3
        private const val STICKERS = "stickers"
        private const val STICKERS_CODE = 4
        private const val STICKERS_ASSET = "stickers_asset"
        private const val STICKERS_ASSET_CODE = 5
        private const val STICKER_PACK_TRAY_ICON_CODE = 6

        // Metadata table columns
        const val STICKER_PACK_IDENTIFIER = "sticker_pack_identifier"
        const val STICKER_PACK_NAME = "sticker_pack_name"
        const val STICKER_PACK_PUBLISHER = "sticker_pack_publisher"
        const val STICKER_PACK_ICON = "sticker_pack_icon"
        const val ANDROID_APP_DOWNLOAD_LINK = "android_play_store_link"
        const val IOS_APP_DOWNLOAD_LINK = "ios_app_download_link"
        const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        const val LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        const val IMAGE_DATA_VERSION = "image_data_version"
        const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        // Sticker table columns
        const val STICKER_FILE_NAME = "sticker_file_name"
        const val STICKER_FILE_EMOJI = "sticker_emoji"
        const val STICKER_ACCESSIBILITY_TEXT = "sticker_accessibility_text"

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
        return when (code) {
            METADATA_CODE, METADATA_COMMITTED_CODE -> getPackMetadataCursor(null)
            METADATA_BY_ID_CODE -> {
                val packIdentifier = uri.lastPathSegment
                getPackMetadataCursor(packIdentifier)
            }
            STICKERS_CODE -> {
                val packIdentifier = uri.lastPathSegment ?: return null
                getStickersCursor(packIdentifier)
            }
            else -> {
                // Fallback: check if path contains metadata or stickers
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
    }

    private fun getPackMetadataCursor(packIdentifier: String?): Cursor {
        val columns = arrayOf(
            STICKER_PACK_IDENTIFIER,
            STICKER_PACK_NAME,
            STICKER_PACK_PUBLISHER,
            STICKER_PACK_ICON,
            ANDROID_APP_DOWNLOAD_LINK,
            IOS_APP_DOWNLOAD_LINK,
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
            allPacks.filter { it.identifier == packIdentifier }
        } else {
            allPacks
        }

        for (pack in packs) {
            repository.ensureTrayIcon(pack)
            cursor.addRow(
                arrayOf<Any?>(
                    pack.identifier,
                    pack.name,
                    pack.publisher,
                    pack.trayImageFile.ifBlank { "tray_icon.png" },
                    "", // android_play_store_link
                    "", // ios_app_download_link
                    pack.publisherEmail,
                    pack.publisherWebsite,
                    pack.privacyPolicyWebsite,
                    pack.licenseAgreementWebsite,
                    pack.imageDataVersion,
                    if (pack.avoidCache) 1 else 0,
                    if (pack.animatedStickerPack) 1 else 0
                )
            )
        }
        return cursor
    }

    private fun getStickersCursor(packIdentifier: String): Cursor {
        val columns = arrayOf(
            STICKER_FILE_NAME,
            STICKER_FILE_EMOJI,
            STICKER_ACCESSIBILITY_TEXT
        )
        val cursor = MatrixCursor(columns)
        val pack = repository.getPack(packIdentifier)
        if (pack != null) {
            for (sticker in pack.stickers) {
                cursor.addRow(
                    arrayOf<Any?>(
                        sticker.imageFileName,
                        sticker.emojis.joinToString(","),
                        ""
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
        val segments = uri.pathSegments
        if (segments.isEmpty()) {
            throw FileNotFoundException("Invalid URI: $uri")
        }

        val fileName = segments.last()
        val packIdentifier = if (segments.size >= 3) {
            segments[segments.size - 2]
        } else if (segments.size == 2 && segments[0] == STICKERS_ASSET) {
            val allPacks = repository.loadPacks()
            allPacks.find { it.trayImageFile == fileName || it.stickers.any { s -> s.imageFileName == fileName } }?.identifier ?: ""
        } else {
            ""
        }

        val pack = if (packIdentifier.isNotEmpty()) repository.getPack(packIdentifier) else repository.loadPacks().firstOrNull()
        if (pack != null) {
            repository.ensureTrayIcon(pack)
        }

        val targetDir = if (pack != null) {
            repository.getPackDirectory(pack.identifier)
        } else {
            File(context?.filesDir, "stickers_asset")
        }

        var targetFile = File(targetDir, fileName)

        // If not found in specific folder, search anywhere in stickers_asset directory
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
