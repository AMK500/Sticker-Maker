package com.amk.stickermaker

import android.app.Application
import com.amk.stickermaker.data.StickerRepository
import com.amk.stickermaker.updater.AppUpdaterManager

class StickerApplication : Application() {

    lateinit var repository: StickerRepository
        private set

    lateinit var updaterManager: AppUpdaterManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = StickerRepository(this)
        updaterManager = AppUpdaterManager(this)
    }
}
