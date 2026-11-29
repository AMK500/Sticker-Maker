package com.amk.stickermaker.whatsapp

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.amk.stickermaker.StickerApplication
import com.amk.stickermaker.media.ImageUtils
import com.amk.stickermaker.model.StickerPack
import java.io.File

object WhatsAppUtil {

    const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"

    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"

    const val PACKAGE_WHATSAPP = "com.whatsapp"
    const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    fun isAppInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun addStickerPackToWhatsApp(
        activity: Activity,
        pack: StickerPack,
        useBusiness: Boolean = false,
        requestCode: Int = 200
    ): Boolean {
        val targetPackage = if (useBusiness) PACKAGE_WHATSAPP_BUSINESS else PACKAGE_WHATSAPP
        if (!isAppInstalled(activity, targetPackage)) {
            val appName = if (useBusiness) "واتساب للأعمال (WhatsApp Business)" else "واتساب (WhatsApp)"
            Toast.makeText(activity, "تطبيق $appName غير مثبت على جهازك", Toast.LENGTH_LONG).show()
            return false
        }

        if (pack.stickers.size < 3) {
            Toast.makeText(activity, "يجب أن تحتوي الحزمة على 3 ملصقات على الأقل لتقبلها واتساب", Toast.LENGTH_LONG).show()
            return false
        }

        if (pack.stickers.size > 30) {
            Toast.makeText(activity, "الحد الأقصى لملصقات الحزمة الواحدة في واتساب هو 30 ملصقاً", Toast.LENGTH_LONG).show()
            return false
        }

        val repo = (activity.application as? StickerApplication)?.repository
        val cleanIdentifier = pack.identifier.replace("-", "_")
        val cleanPack = pack.copy(identifier = cleanIdentifier, animatedStickerPack = false)

        val packDir = repo?.getPackDirectory(cleanPack.identifier) ?: File(activity.filesDir, "stickers_asset/${cleanPack.identifier}")
        if (!packDir.exists()) packDir.mkdirs()

        // 1. Ensure tray icon is strictly generated, 96x96 PNG < 50KB
        repo?.ensureTrayIcon(cleanPack)

        // 2. Strict WhatsApp Rule: All stickers must be valid 512x512 WebP strictly under 100KB (<= 95KB)
        for (sticker in cleanPack.stickers) {
            val file = File(packDir, sticker.imageFileName)
            if (file.exists()) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) {
                    val resized = ImageUtils.resizeAndPad(bmp, 512)
                    ImageUtils.saveAsWebp(resized, file, 95 * 1024)
                }
            }
        }

        // Save normalized pack
        repo?.addOrUpdatePack(cleanPack)

        // 3. Grant URI read permission explicitly to WhatsApp for all provider endpoints
        try {
            val baseUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}")
            val metadataUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/metadata")
            val metadataPackUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/metadata/${cleanPack.identifier}")
            val stickersUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/stickers/${cleanPack.identifier}")
            val assetsUri = Uri.parse("content://${StickerContentProvider.AUTHORITY}/stickers_asset/${cleanPack.identifier}")

            listOf(baseUri, metadataUri, metadataPackUri, stickersUri, assetsUri).forEach { uri ->
                activity.grantUriPermission(
                    targetPackage,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        } catch (ignored: Exception) {}

        val intent = Intent().apply {
            action = ACTION_ENABLE_STICKER_PACK
            putExtra(EXTRA_STICKER_PACK_ID, cleanPack.identifier)
            putExtra(EXTRA_STICKER_PACK_AUTHORITY, StickerContentProvider.AUTHORITY)
            putExtra(EXTRA_STICKER_PACK_NAME, cleanPack.name)
            setPackage(targetPackage)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        return try {
            activity.startActivityForResult(intent, requestCode)
            true
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, "تعذر فتح واتساب لإضافة الحزمة", Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * Share Video Sticker with Audio directly to WhatsApp Chat
     */
    fun shareVideoStickerWithAudio(context: Context, videoFile: File, targetPackage: String? = PACKAGE_WHATSAPP) {
        if (!videoFile.exists()) {
            Toast.makeText(context, "ملف الفيديو غير موجود", Toast.LENGTH_SHORT).show()
            return
        }

        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            videoFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            targetPackage?.let {
                if (isAppInstalled(context, it)) {
                    setPackage(it)
                }
            }
        }

        try {
            context.startActivity(Intent.createChooser(shareIntent, "إرسال ملصق فيديو بالصوت إلى واتساب"))
        } catch (e: Exception) {
            Toast.makeText(context, "فشل في إرسال الفيديو: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
