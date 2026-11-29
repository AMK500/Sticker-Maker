package com.amk.stickermaker

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.amk.stickermaker.data.StickerRepository
import com.amk.stickermaker.updater.AppUpdaterManager

class StickerApplication : Application(), ImageLoaderFactory {

    lateinit var repository: StickerRepository
        private set

    lateinit var updaterManager: AppUpdaterManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = StickerRepository(this)
        updaterManager = AppUpdaterManager(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .respectCacheHeaders(false)
            .build()
    }
}
