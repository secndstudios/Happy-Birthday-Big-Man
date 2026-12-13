package com.imanol.studio

import android.app.Application
import com.imanol.studio.core.Prefs
import com.imanol.studio.data.NetRepo
import com.imanol.studio.data.Repo
import com.imanol.studio.ui.Images

/** Arranque mínimo: nada pesado aquí, para que la app abra rápido. */
class StudioApp : Application(), androidx.work.Configuration.Provider {
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().setMinimumLoggingLevel(android.util.Log.ERROR).build()

    val prefs: Prefs by lazy { Prefs(this) }
    val repo: Repo by lazy { NetRepo(this, prefs) }

    override fun onCreate() {
        super.onCreate()
        Images.init(this)
    }
}
